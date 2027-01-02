package com.example.sw25floating.character

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.graphics.Color
import android.widget.HorizontalScrollView
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterFeat
import com.example.sw25floating.data.MasterRace
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.AdventureBackupManager
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.DataManagementUiHelper
import android.widget.ImageView
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.data.Sw25EquipSort
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.world.RaxiaWorldRepository
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class CharacterActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CHAR_ID = "extra_char_id"
        const val EXTRA_CREATE_NEW = "extra_create_new"
        const val EXTRA_OPEN_RACE_PICKER = "extra_open_race_picker"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_OPEN_OPB_AUTOBUILD = "extra_open_opb_autobuild"

        const val TAB_INDEX_STATUS = 0
        const val TAB_INDEX_SKILLS = 1
        const val TAB_INDEX_MAGIC = 2
        const val TAB_INDEX_CHECKS = 3
        const val TAB_INDEX_EQUIP = 4
        const val TAB_INDEX_ASSETS = 5
        const val TAB_INDEX_COMPANIONS = 6
    }

    private lateinit var db: Sw25Database
    private var races: List<MasterRace> = emptyList()
    private var generalSkillNames: List<String> = emptyList()
    private var godNames: List<String> = emptyList()
    private var allMasterWeapons: List<MasterWeapon> = emptyList()
    private var allMasterArmors: List<MasterArmor> = emptyList()
    private var allMasterAccessories: List<MasterAccessory> = emptyList()

    private var currentId: String = ""
    private var characters: List<CharacterSheet> = emptyList()

    private var isBindingUi: Boolean = false
    private var isSyncingFaith: Boolean = false
    private var isDirty: Boolean = false
    private var hideUnlearnedSkills: Boolean = false
    private var isCreationMode: Boolean = false
    private var activeTabIndex: Int = TAB_INDEX_STATUS
    private var savedBaselineSheet: CharacterSheet? = null
    private lateinit var hsvCharSubtabs: HorizontalScrollView
    private lateinit var containerMagicDynamic: LinearLayout

    // ==================== 動的状態モデル ====================
    private val skillLevels = mutableMapOf<String, Int>()
    private data class SkillRowHolder(
        val def: SkillDef,
        val rootView: LinearLayout,
        val tvTitle: TextView,
        val tvRestriction: TextView,
        val tvSubInfo: TextView,
        val tvLevel: TextView,
        val etPriestFaith: AutoCompleteTextView?
    )
    private val skillRowHolders = mutableMapOf<String, SkillRowHolder>()

    private data class MutableCommonSkill(var name: String, var level: Int)
    private val commonSkillItems = mutableListOf<MutableCommonSkill>()

    private val featSlotValues = mutableMapOf<String, String>()
    private val artSlotValues = mutableMapOf<String, MutableList<String>>()
    private var legacyCombatFeatsFallback: String = ""
    private var legacyCraftsFallback: String = ""

    private data class MutableLang(var name: String, var speak: Boolean, var read: Boolean)
    private val customLanguages = mutableListOf<MutableLang>()

    private data class MutableWeapon(
        var name: String = "",
        var usage: String = "1H",
        var reqStr: Int = 0,
        var hitMod: Int = 0,
        var k: Int = 10,
        var critical: Int = 10,
        var extraDb: Int = 0,
        var category: String = "ソード",
        var skillKey: String = "lvFig",
        var note: String = "",
        var isDedicated: Boolean = false,
        var tvSkillValue: TextView? = null,
        var tvHitValue: TextView? = null,
        var tvPowerValue: TextView? = null,
        var tvDbValue: TextView? = null,
        var tvLiveSummary: TextView? = null
    ) {
        fun toEntry(): WeaponEntry = WeaponEntry(
            name = name.trim(),
            usage = usage.ifBlank { "1H" },
            reqStr = reqStr,
            hitMod = hitMod,
            k = k.coerceIn(0, 100),
            critical = critical.let { if (it <= 0) 10 else it }.coerceAtLeast(3),
            extraDb = extraDb,
            category = category.ifBlank { "ソード" },
            skillKey = skillKey,
            note = note,
            isDedicated = isDedicated
        )
    }
    private val weaponItems = mutableListOf<MutableWeapon>()

    private data class MutableArmor(
        var slotRole: String = "鎧", // "鎧" | "盾" | "他"
        var name: String = "",
        var category: String = "非金属鎧",
        var reqStr: Int = 0,
        var evaMod: Int = 0,
        var defPoint: Int = 0,
        var note: String = "",
        var isDedicated: Boolean = false
    ) {
        fun normalizedCategory(): String = when (slotRole) {
            "盾" -> "盾"
            "他" -> "その他"
            else -> if (category in Sw25EquipSort.BODY_ARMOR_CATEGORIES) category else "非金属鎧"
        }

        fun toEntry(equipped: Boolean): ArmorEntry = ArmorEntry(
            name = name,
            category = normalizedCategory(),
            reqStr = reqStr,
            evaMod = evaMod,
            defPoint = defPoint,
            note = note,
            isDedicated = isDedicated,
            equipped = equipped
        )
    }
    private val armorItems = mutableListOf<MutableArmor>()

    private data class MutableArmorCombo(
        var skillKey: String = "auto",
        val checkedIndices: MutableSet<Int> = mutableSetOf(0, 1, 2),
        var note: String = "",
        var tvResult: TextView? = null
    ) {
        fun toEntry(maxIndex: Int): ArmorComboEntry = ArmorComboEntry(
            skillKey = skillKey,
            checkedIndices = checkedIndices.filter { it in 0..maxIndex }.sorted(),
            note = note
        )
    }
    private val armorComboItems = mutableListOf<MutableArmorCombo>()

    private data class MutableAccessory(
        val slot: String,
        var name: String = "",
        var note: String = "",
        val isSubSlot: Boolean = false,
        var dedicatedType: String = ""
    ) {
        fun toEntry(): AccessoryEntry = AccessoryEntry(
            slot = slot,
            name = name,
            note = note,
            isSubSlot = isSubSlot,
            dedicatedType = dedicatedType
        )
    }
    private val accessoryItems = mutableListOf<MutableAccessory>()

    private data class MutableHonorItem(var name: String = "", var points: Int = 0) {
        fun toEntry(): HonorItemEntry = HonorItemEntry(name, points)
    }
    private val honorItemList = mutableListOf<MutableHonorItem>()
    private val ownedInventoryList = mutableListOf<OwnedItemEntry>()
    private var currentRegionIdState: String = "region_adventurer_city"
    private var initialExpState: Int = 3000
    private var earnedExpState: Int = 0
    private var fumbleExpState: Int = 0
    private var moneyState: Int = 1200
    private val assetLogList = mutableListOf<AssetLogEntry>()
    private var isAssetLogExpanded: Boolean = false

    private data class EtPadRowRefs(
        val labelView: TextView,
        val valView: TextView,
        val ptView: TextView,
        val growView: TextView
    )
    private val etPadRows = mutableListOf<EtPadRowRefs>()

    // ==================== XMLバインドViews ====================
    private lateinit var tvHeaderTitle: TextView
    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var tvUnsavedBadge: TextView
    private lateinit var btnCharSelect: Button
    private lateinit var scrollCharBody: ScrollView
    private lateinit var tabButtons: List<TextView>
    private lateinit var tabPanels: List<LinearLayout>

    // Tab 0
    private lateinit var containerBasicRegisteredMode: LinearLayout
    private lateinit var containerBasicCreationMode: LinearLayout
    private lateinit var btnFinishCreationRegister: Button
    private lateinit var etName: EditText
    private lateinit var spRacePicker: Spinner
    private lateinit var btnOpenArRacePicker: Button
    private lateinit var btnOpenBirthPicker: Button
    private lateinit var btnOpenAbyssCursePicker: Button
    private lateinit var btnToggleRacialForm: Button
    private lateinit var tvArRaceSummaryCard: TextView
    private lateinit var etRace: EditText
    private lateinit var etRaceAbility: EditText
    private var inPartyState: Boolean = true
    private var sampleOriginIdState: String = ""
    private var mountConfigState: CharacterMountConfig = CharacterMountConfig()
    private var golemConfigState: CharacterGolemConfig = CharacterGolemConfig()
    private var undeadConfigState: CharacterUndeadConfig = CharacterUndeadConfig()
    private var bardPetsState: List<String> = emptyList()
    private var familiarConfigState: CharacterFamiliarConfig = CharacterFamiliarConfig()
    private var doorImpConfigState: MonstrousLoreCatalog.CharacterDoorImpConfig = MonstrousLoreCatalog.CharacterDoorImpConfig()
    private var bottleDollConfigState: MartialSchoolCatalog.CharacterBottleDollConfig = MartialSchoolCatalog.CharacterBottleDollConfig()
    private var fairyContractPatternState: String = "4系統"
    private var vagrantLv5LootFeatState: String = "" 
    private var isVagrantState: Boolean = false
    private var opbCategoryTypeState: String = ""
    private var opbEnvironmentState: String = ""
    private var opbChildhoodState: String = ""
    private var opbAdolescenceState: String = ""
    private var opbYoungAdultState: String = ""
    private var opbHappeningsState: String = ""
    private var opbReasonState: String = ""
    private var opbProvenanceNoteState: String = ""
    private var personalityCreed1State: String = ""
    private var personalityCreed2State: String = ""
    private var personalityPrideState: String = ""
    private var neighborRelationState: String = ""
    private var swordGraceEnabledState: Boolean = false
    private var swordGraceAvailableState: Boolean = false
    private var swordGracePhraseState: String = ""
    private var pixelIconIdState: String = ""
    private lateinit var ivCharPixelIcon: ImageView
    private lateinit var btnRollRandomName: Button
    private lateinit var btnOpenOpbWorkshop: Button
    private lateinit var btnRestoreSwordGrace: Button
    private lateinit var tvOpbProfileSummaryCard: TextView
    private lateinit var btnOpenActionCheckRoller: Button
    private lateinit var btnOpenOpbEquipPack: Button
    private lateinit var containerCompanionsDynamic: LinearLayout
    private var cachedMasterMounts: List<com.example.sw25floating.data.MasterMount> = emptyList()
    private var cachedMasterGolems: List<com.example.sw25floating.data.MasterMonster> = emptyList()
    private lateinit var btnToggleProfileMore: TextView
    private lateinit var layoutProfileMore: LinearLayout
    private lateinit var etAka: EditText
    private lateinit var etAkaRuby: EditText
    private lateinit var etPlayer: EditText
    private lateinit var etGroup: EditText
    private lateinit var etTags: EditText
    private lateinit var etAge: EditText
    private lateinit var etGender: EditText
    private lateinit var etSin: EditText
    private lateinit var etBirth: EditText
    private lateinit var etFaith: AutoCompleteTextView

    private lateinit var etTec: EditText
    private lateinit var etPhy: EditText
    private lateinit var etSpi: EditText
    private lateinit var tvLblA: TextView
    private lateinit var tvLblB: TextView
    private lateinit var tvLblC: TextView
    private lateinit var tvLblD: TextView
    private lateinit var tvLblE: TextView
    private lateinit var tvLblF: TextView
    private lateinit var etA: EditText
    private lateinit var etB: EditText
    private lateinit var etC: EditText
    private lateinit var etD: EditText
    private lateinit var etE: EditText
    private lateinit var etF: EditText
    private lateinit var etGrowA: EditText
    private lateinit var etGrowB: EditText
    private lateinit var etGrowC: EditText
    private lateinit var etGrowD: EditText
    private lateinit var etGrowE: EditText
    private lateinit var etGrowF: EditText
    private lateinit var etAddA: EditText
    private lateinit var etAddB: EditText
    private lateinit var etAddC: EditText
    private lateinit var etAddD: EditText
    private lateinit var etAddE: EditText
    private lateinit var etAddF: EditText

    private lateinit var tvBaseDex: TextView
    private lateinit var tvBaseAgi: TextView
    private lateinit var tvBaseStr: TextView
    private lateinit var tvBaseVit: TextView
    private lateinit var tvBaseInt: TextView
    private lateinit var tvBaseMnd: TextView
    private lateinit var tvBonusDex: TextView
    private lateinit var tvBonusAgi: TextView
    private lateinit var tvBonusStr: TextView
    private lateinit var tvBonusVit: TextView
    private lateinit var tvBonusInt: TextView
    private lateinit var tvBonusMnd: TextView

    private lateinit var tvPtBase: TextView
    private lateinit var tvPtAf: TextView
    private lateinit var tvGrowSum: TextView
    private lateinit var spPointBuyMode: Spinner
    private lateinit var layoutEtPad: LinearLayout
    private lateinit var tvGlobalAtBanner: TextView

    private lateinit var tvFormulaVitRes: TextView
    private lateinit var etVitResistAdd: EditText
    private lateinit var tvTotalVitRes: TextView
    private lateinit var tvFormulaHp: TextView
    private lateinit var etHpAdd: EditText
    private lateinit var tvTotalHp: TextView
    private lateinit var tvFormulaMndRes: TextView
    private lateinit var etMndResistAdd: EditText
    private lateinit var tvTotalMndRes: TextView
    private lateinit var tvFormulaMp: TextView
    private lateinit var etMpAdd: EditText
    private lateinit var tvTotalMp: TextView
    private lateinit var tvExpRemainSummary: TextView
    private lateinit var etExp: EditText
    private lateinit var tvAdvLevelBig: TextView

    private lateinit var btnGainExpBasic: Button

    // Tab 1
    private lateinit var tvSkillsExpHeader: TextView
    private lateinit var tvSkillsExpBreakdown: TextView
    private lateinit var btnGainExpSkills: Button
    private lateinit var btnToggleUnlearnedSkills: Button
    private lateinit var tvCatWarriorSummary: TextView
    private lateinit var tvCatMagicSummary: TextView
    private lateinit var tvCatOtherSummary: TextView
    private lateinit var containerSkillsWarrior: LinearLayout
    private lateinit var containerSkillsMagic: LinearLayout
    private lateinit var containerSkillsOther: LinearLayout
    private lateinit var tvCommonSkillTotal: TextView
    private lateinit var containerCommonSkills: LinearLayout

    // Tab 2
    private lateinit var cbShowUnmetLevel: CheckBox
    private lateinit var cbAllowVagrant: CheckBox
    private lateinit var cbShowAllFeatLevels: CheckBox
    private lateinit var pillToggleUnmetLevel: TextView
    private lateinit var pillToggleAllowVagrant: TextView
    private lateinit var pillToggleAllFeatLevels: TextView
    private var cachedMasterFeatsByName: Map<String, MasterFeat> = emptyMap()
    private var cachedMasterArtsByName: Map<String, MasterArt> = emptyMap()
    private lateinit var containerFeatSlots: LinearLayout
    private lateinit var tvAutoFeatsBox: TextView
    private lateinit var containerArtSlots: LinearLayout
    private lateinit var etMysticArts: EditText
    private lateinit var etStatusEffects: EditText

    private lateinit var tvMonsterLoreDetail: TextView
    private lateinit var tvMonsterLoreBase: TextView
    private lateinit var etMonsterLoreAdd: EditText
    private lateinit var tvMonsterLoreTotal: TextView
    private lateinit var tvInitiativeDetail: TextView
    private lateinit var tvInitiativeBase: TextView
    private lateinit var etInitiativeAdd: EditText
    private lateinit var tvInitiativeTotal: TextView
    private lateinit var tvLimitMove: TextView
    private lateinit var tvNormalMoveBase: TextView
    private lateinit var etMobilityAdd: EditText
    private lateinit var tvNormalMoveTotal: TextView
    private lateinit var tvDashMove: TextView
    private lateinit var etPackTecAdd: EditText
    private lateinit var etPackAgiAdd: EditText
    private lateinit var etPackObsAdd: EditText
    private lateinit var etPackKnoAdd: EditText
    private lateinit var containerPackageRows: LinearLayout
    private lateinit var tvMagicPowerList: TextView

    private lateinit var tvLangLearnHint: TextView
    private lateinit var containerRaceLanguages: LinearLayout
    private lateinit var containerCustomLanguages: LinearLayout
    private lateinit var cbDisableAutoLang: CheckBox

    // Tab 3
    private lateinit var tvEquipLivePreview: TextView
    private lateinit var containerEquipKpiDashboard: LinearLayout
    private lateinit var cbPhysFang: CheckBox
    private lateinit var cbPhysTail: CheckBox
    private lateinit var pillTogglePhysFang: TextView
    private lateinit var pillTogglePhysTail: TextView
    private lateinit var tvEquipRuleAudit: TextView
    private lateinit var containerWeapons: LinearLayout
    private lateinit var containerArmors: LinearLayout
    private lateinit var containerArmorCombos: LinearLayout
    private lateinit var containerAccessories: LinearLayout

    // Tab 4
    private lateinit var tvAssetsExpSummary: TextView
    private lateinit var tvAssetsExpBreakdown: TextView
    private lateinit var btnGainExpAssets: Button
    private lateinit var btnAdjustMoneyAssets: Button
    private lateinit var btnEditInitialReg: Button
    private lateinit var btnToggleAssetLog: TextView
    private lateinit var layoutAssetLogAccordion: LinearLayout
    private lateinit var containerAssetLogs: LinearLayout
    private lateinit var etMoney: EditText
    private lateinit var etDeposit: EditText
    private lateinit var etDebt: EditText
    private lateinit var containerOwnedInventory: LinearLayout
    private lateinit var etItems: EditText
    private lateinit var tvHonorSummary: TextView
    private lateinit var etHonor: EditText
    private lateinit var etDishonorOffset: EditText
    private lateinit var etDishonor: EditText
    private lateinit var spAdventurerRank: Spinner
    private lateinit var spBarbarosRank: Spinner
    private lateinit var containerHonorItems: LinearLayout
    private lateinit var etRegNote: EditText
    private lateinit var etAppearanceMemo: EditText
    private lateinit var etSessionHistory: EditText

    private val weaponSkillOptions = listOf(
        "lvFig" to "ファイター",
        "lvGra" to "グラップラー",
        "lvBat" to "バトルダンサー",
        "lvVit" to "ヴァイタルスミス",
        "lvFen" to "フェンサー",
        "lvSho" to "シューター",
        "lvMag" to "マギテック",
        "lvPhy" to "フィジカルマスター"
    )

    private val evasionSkillOptions = listOf(
        "auto" to "自動(最高Lv)",
        "lvFig" to "ファイター",
        "lvGra" to "グラップラー",
        "lvBat" to "バトルダンサー",
        "lvFen" to "フェンサー",
        "lvSho" to "シューター(体術)",
        "none" to "なし(0)"
    )

    private val accessoryDedicatedOptions = listOf(
        "" to "通常",
        "HP" to "専用HP+2",
        "MP" to "専用MP+2"
    )

    private var pendingYutoExportSheet: CharacterSheet? = null
    private var pendingYutoImportJoinParty: Boolean = true
    private var pendingYutoImportOverwriteCurrent: Boolean = false

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val targetSheet = pendingYutoExportSheet ?: buildSheetFromUi()
                    pendingYutoExportSheet = null
                    val json = YutoSheetConverter.toJson(targetSheet).toString(2)
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "「${targetSheet.characterName}」のゆとシートⅡ互換JSONを書き出しました", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "出力失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val trimmed = raw.trim().removePrefix("\uFEFF")
                        val inspection = AdventureBackupManager.inspectAndPreviewInputJson(this, trimmed)
                        if (inspection.kind == AdventureBackupManager.DetectedInputKind.ADVENTURE_BACKUP && !pendingYutoImportOverwriteCurrent) {
                            DataManagementUiHelper.showBackupImportPreviewBottomSheet(this, trimmed) { report ->
                                characters = CharacterRepository.loadAll(this)
                                val target = report.primaryImportedSheet ?: characters.firstOrNull()
                                if (target != null) {
                                    isCreationMode = false
                                    applySheetToUi(target, markDirty = false)
                                }
                                refreshSavedCountUi()
                            }
                        } else {
                            val notes = mutableListOf<String>()
                            val overwriteId = if (pendingYutoImportOverwriteCurrent && currentId.isNotBlank()) currentId else null
                            val sheet = if (trimmed.startsWith("[")) {
                                val arr = JSONArray(trimmed)
                                var first: CharacterSheet? = null
                                for (i in 0 until arr.length()) {
                                    val o = arr.optJSONObject(i) ?: continue
                                    val s = AdventureBackupManager.importSingleYutoCharacter(
                                        context = this,
                                        rawObj = o,
                                        forceInParty = if (i == 0 && overwriteId != null) null else pendingYutoImportJoinParty,
                                        overwriteTargetId = if (i == 0) overwriteId else null,
                                        notesOut = notes
                                    )
                                    if (first == null) first = s
                                }
                                first ?: throw IllegalArgumentException("有効なキャラクターデータが見つかりません")
                            } else {
                                val obj = org.json.JSONObject(trimmed)
                                val charObj = if (obj.has("characters") && (obj.optJSONArray("characters")?.length() ?: 0) > 0) {
                                    obj.getJSONArray("characters").getJSONObject(0)
                                } else {
                                    obj
                                }
                                AdventureBackupManager.importSingleYutoCharacter(
                                    context = this,
                                    rawObj = charObj,
                                    forceInParty = if (overwriteId != null) null else pendingYutoImportJoinParty,
                                    overwriteTargetId = overwriteId,
                                    notesOut = notes
                                )
                            }
                            characters = CharacterRepository.loadAll(this)
                            isCreationMode = false
                            applySheetToUi(sheet, markDirty = false)
                            refreshSavedCountUi()
                            val convMsg = if (notes.isNotEmpty()) "（自動コンバート${notes.distinct().size}件適用）" else ""
                            Toast.makeText(this, "「${sheet.characterName}」を読み込み保存しました$convMsg", Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val exportAdventureBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    if (isDirty) saveCurrentCharacter(silent = true)
                    val payload = AdventureBackupManager.exportAdventureDataJson(this)
                    contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "冒険データ全体のバックアップJSONを書き出しました", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "バックアップ出力失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val importAdventureBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        DataManagementUiHelper.showBackupImportPreviewBottomSheet(this, raw) { report ->
                            characters = CharacterRepository.loadAll(this)
                            val target = report.primaryImportedSheet ?: characters.firstOrNull()
                            if (target != null) {
                                isCreationMode = false
                                applySheetToUi(target, markDirty = false)
                            }
                            refreshSavedCountUi()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "バックアップ読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_character)

        db = Sw25Database.getInstance(this)
        races = db.loadRaces()
        generalSkillNames = (EpicTreasuryCatalog.GENERAL_SKILLS_72.map { it.skillName } + db.loadGeneralSkillNames()).distinct()
        godNames = db.loadGodNames()
        allMasterWeapons = db.searchWeapons(limit = 500)
        allMasterArmors = db.searchArmors(limit = 200)
        allMasterAccessories = db.loadAccessories()

        bindViews()
        setupTabs()
        setupSpinnersAndAutoComplete()
        buildAdventurerSkillRows()
        buildEtQuickPad()
        setupRealtimeWatchers()
        setupButtonActions()
        setupBackNavigationGuard()

        characters = CharacterRepository.loadAll(this)
        val reqCreateNew = intent.getBooleanExtra(EXTRA_CREATE_NEW, false)
        val reqCharId = intent.getStringExtra(EXTRA_CHAR_ID).orEmpty()
        val reqOpenRace = intent.getBooleanExtra(EXTRA_OPEN_RACE_PICKER, false)

        RaxiaWorldRepository.tryAutoDeliverReadyCraftOrders(this, showToast = true)
        characters = CharacterRepository.loadAll(this)
        when {
            reqCreateNew -> {
                isCreationMode = true
                applySheetToUi(CharacterSheet(characterName = "新規冒険者", inParty = true), markDirty = true)
            }
            reqCharId.isNotBlank() -> {
                val target = characters.firstOrNull { it.id == reqCharId } ?: characters.firstOrNull()
                if (target != null) {
                    isCreationMode = false
                    applySheetToUi(target, markDirty = false)
                } else {
                    isCreationMode = true
                    applySheetToUi(CharacterSheet(characterName = "新規冒険者", inParty = true), markDirty = false)
                }
            }
            characters.isNotEmpty() -> {
                isCreationMode = false
                val partyFirst = characters.firstOrNull { it.inParty } ?: characters.first()
                applySheetToUi(partyFirst, markDirty = false)
            }
            else -> {
                isCreationMode = true
                applySheetToUi(CharacterSheet(characterName = "新規冒険者", inParty = true), markDirty = false)
            }
        }
        refreshSavedCountUi()
        val reqTab = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
        if (reqTab in tabButtons.indices) {
            switchTab(reqTab)
        }
        val reqOpenOpbAuto = intent.getBooleanExtra(EXTRA_OPEN_OPB_AUTOBUILD, false)
        if (reqOpenOpbAuto) {
            window.decorView.post { showAutoBuildDialog(fromHomeQuickCreate = true) }
        } else if (reqCreateNew || reqOpenRace) {
            window.decorView.post { showArcaneRelicRacePickerDialog() }
        }
    }

    override fun onResume() {
        super.onResume()
        RaxiaWorldRepository.tryAutoDeliverReadyCraftOrders(this, showToast = true)
        allMasterWeapons = db.searchWeapons(limit = 600)
        allMasterArmors = db.searchArmors(limit = 300)
        allMasterAccessories = db.loadAccessories()
        cachedMasterFeatsByName = db.searchFeats("").associateBy { it.name.removePrefix("《").removeSuffix("》").trim() }
        cachedMasterArtsByName = db.searchArts("").associateBy { it.name.removePrefix("【").removeSuffix("】").trim() }
        val reloaded = CharacterRepository.loadAll(this)
        if (reloaded.isNotEmpty()) {
            characters = reloaded
            refreshSavedCountUi()
            if (currentId.isNotBlank()) {
                characters.firstOrNull { it.id == currentId }?.let { latest ->
                    if (!isDirty) {
                        applySheetToUi(latest, markDirty = false)
                    } else {
                        // 未保存編集中でも、戦闘ピンゾロ自動反映やショップ売買で更新された経験点・所持金・所持品・ログは即時マージする
                        val expChanged = latest.initialExp != initialExpState ||
                            latest.earnedExp != earnedExpState ||
                            latest.fumbleExp != fumbleExpState
                        val moneyOrInvChanged = latest.money != moneyState ||
                            latest.assetLogs.size != assetLogList.size ||
                            latest.ownedInventory != ownedInventoryList ||
                            latest.mountConfig != mountConfigState ||
                            latest.golemConfig != golemConfigState ||
                            latest.doorImpConfig != doorImpConfigState ||
                            latest.swordGraceAvailable != swordGraceAvailableState
                        if (expChanged || moneyOrInvChanged) {
                            isBindingUi = true
                            try {
                                swordGraceAvailableState = latest.swordGraceAvailable
                                initialExpState = latest.initialExp
                                earnedExpState = latest.earnedExp
                                fumbleExpState = latest.fumbleExp
                                moneyState = latest.money
                                assetLogList.clear()
                                assetLogList.addAll(latest.assetLogs)
                                ownedInventoryList.clear()
                                ownedInventoryList.addAll(latest.ownedInventory)
                                mountConfigState = latest.mountConfig
                                golemConfigState = latest.golemConfig
                                undeadConfigState = latest.undeadConfig
                                bardPetsState = latest.bardPets
                                familiarConfigState = latest.familiarConfig
                                doorImpConfigState = latest.doorImpConfig
                                etExp.setText(fmtNum(initialExpState + earnedExpState + fumbleExpState))
                                etMoney.setText(fmtNum(moneyState))
                            } finally {
                                isBindingUi = false
                            }
                            savedBaselineSheet = savedBaselineSheet?.copy(
                                swordGraceAvailable = latest.swordGraceAvailable,
                                initialExp = latest.initialExp,
                                earnedExp = latest.earnedExp,
                                fumbleExp = latest.fumbleExp,
                                exp = latest.initialExp + latest.earnedExp + latest.fumbleExp,
                                money = latest.money,
                                assetLogs = latest.assetLogs,
                                ownedInventory = latest.ownedInventory,
                                mountConfig = latest.mountConfig,
                                golemConfig = latest.golemConfig,
                                undeadConfig = latest.undeadConfig,
                                bardPets = latest.bardPets,
                                familiarConfig = latest.familiarConfig,
                                doorImpConfig = latest.doorImpConfig
                            )
                            renderOwnedInventorySection()
                            renderAssetLogsSection()
                            recalculateAll()
                        }
                    }
                }
            }
        }
    }

    private fun openShopForCurrentCharacter(initialKind: String = "", initialSubCategory: String = "") {
        val saved = saveCurrentCharacter(silent = true)
        val intent = Intent(this, ShopActivity::class.java)
            .putExtra(ShopActivity.EXTRA_CHAR_ID, saved.id)
            .putExtra(ShopActivity.EXTRA_INITIAL_KIND, initialKind)
            .putExtra(ShopActivity.EXTRA_INITIAL_SUB_CATEGORY, initialSubCategory)
        startActivity(intent)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun setDirty(dirty: Boolean) {
        isDirty = dirty
        tvUnsavedBadge.visibility = if (dirty) View.VISIBLE else View.GONE
    }

    private fun summarizeUnsavedChanges(before: CharacterSheet?, now: CharacterSheet): List<String> {
        if (before == null) {
            return listOf("✨ 新規作成中のキャラクター（「${now.characterName}」 / ${now.race}）")
        }
        val diffs = mutableListOf<String>()
        if (before.characterName != now.characterName) {
            diffs.add("✏️ 名前: 「${before.characterName}」 → 「${now.characterName}」")
        }
        if (before.race != now.race || before.birth != now.birth || before.raceAbility != now.raceAbility) {
            diffs.add("🧬 種族・生まれ: ${before.race}(${before.birth.ifBlank { "-" }}) → ${now.race}(${now.birth.ifBlank { "-" }})")
        }
        if (before.aka != now.aka || before.faith != now.faith || before.age != now.age || before.gender != now.gender || before.sin != now.sin) {
            val parts = mutableListOf<String>()
            if (before.aka != now.aka) parts.add("二つ名")
            if (before.faith != now.faith) parts.add("信仰(${now.faith.ifBlank { "なし" }})")
            if (before.age != now.age || before.gender != now.gender) parts.add("年齢/性別")
            if (before.sin != now.sin) parts.add("穢れ(${before.sin}→${now.sin})")
            diffs.add("👤 プロフィール: ${parts.joinToString("・")}を変更")
        }

        // 能力値差分
        val statLabels = listOf(
            Triple("器用", before.dex(), now.dex()),
            Triple("敏捷", before.agi(), now.agi()),
            Triple("筋力", before.str(), now.str()),
            Triple("生命", before.vit(), now.vit()),
            Triple("知力", before.intel(), now.intel()),
            Triple("精神", before.mnd(), now.mnd())
        ).filter { it.second != it.third }
        if (statLabels.isNotEmpty()) {
            diffs.add("📊 能力値: " + statLabels.joinToString("・") { "${it.first} ${it.second}→${it.third}" })
        } else if (
            before.vitResistAdd != now.vitResistAdd || before.mndResistAdd != now.mndResistAdd ||
            before.hpAdd != now.hpAdd || before.mpAdd != now.mpAdd
        ) {
            diffs.add("❤️ HP/MP・抵抗力の固定補正を変更")
        }

        // 冒険者技能差分
        val skDiffs = CharacterSheet.SKILL_DEFS.mapNotNull { def ->
            val bLv = before.skillLevel(def.key)
            val nLv = now.skillLevel(def.key)
            when {
                bLv == nLv -> null
                bLv == 0 -> "${def.name} Lv.$nLv(新規)"
                nLv == 0 -> "${def.name}(解除)"
                else -> "${def.name} Lv.$bLv→$nLv"
            }
        }
        if (skDiffs.isNotEmpty()) {
            diffs.add("📘 技能: " + skDiffs.take(3).joinToString("・") + (if (skDiffs.size > 3) " ほか${skDiffs.size - 3}件" else ""))
        }
        if (before.commonSkills != now.commonSkills) {
            val cs = now.commonSkills.joinToString("・") { "${it.name}Lv.${it.level}" }.ifBlank { "なし" }
            diffs.add("🛠 一般技能: $cs")
        }

        // 戦闘特技・技芸・流派秘伝
        if (before.featSlots != now.featSlots) {
            val changedSlots = (before.featSlots.keys + now.featSlots.keys).distinct().mapNotNull { k ->
                val bv = before.featSlots[k].orEmpty()
                val nv = now.featSlots[k].orEmpty()
                if (bv == nv) null
                else {
                    val slotName = if (k == "bat") "舞闘枠" else "Lv.$k"
                    val clean = nv.removePrefix("《").removeSuffix("》")
                    if (clean.isEmpty()) "$slotName:解除" else "$slotName:《$clean》"
                }
            }
            if (changedSlots.isNotEmpty()) {
                diffs.add("⚡ 戦闘特技: " + changedSlots.take(3).joinToString("・"))
            }
        }
        if (before.artSlots != now.artSlots) {
            val changedArtCats = (before.artSlots.keys + now.artSlots.keys).distinct().filter {
                before.artSlots[it].orEmpty() != now.artSlots[it].orEmpty()
            }
            if (changedArtCats.isNotEmpty()) {
                diffs.add("✨ 技芸(${changedArtCats.joinToString("・")})の習得枠を変更")
            }
        }
        if (before.mysticArtsText != now.mysticArtsText || before.statusEffectNote != now.statusEffectNote) {
            diffs.add("🥋 秘伝・各種影響表メモを更新")
        }

        // 武器・防具・装飾品
        if (before.weapons != now.weapons) {
            val wSummary = now.weapons.mapIndexedNotNull { idx, w ->
                val bw = before.weapons.getOrNull(idx)
                if (bw == w) null
                else {
                    val sk = CharacterSheet.SKILL_DEF_MAP[w.skillKey]?.name ?: ""
                    val wName = w.name.ifBlank { "未装備" }
                    "#${idx + 1} $wName" + (if (sk.isNotEmpty() && bw?.skillKey != w.skillKey) "($sk)" else "") +
                        (if (bw?.isDedicated != w.isDedicated) if (w.isDedicated) "[専用ON]" else "[専用OFF]" else "")
                }
            }
            val label = if (wSummary.isNotEmpty()) wSummary.take(2).joinToString(" ／ ") else "枠構成を変更"
            diffs.add("⚔ 武器: $label")
        }
        if (before.armors != now.armors || before.armorCombos != now.armorCombos ||
            before.hasPhysicalFang != now.hasPhysicalFang || before.hasPhysicalTail != now.hasPhysicalTail
        ) {
            val eqArmors = now.armors.filter { it.name.isNotBlank() }.joinToString("・") { it.name }.ifBlank { "未装備" }
            val (_, defNow) = now.primaryDefensePair()
            diffs.add("🛡 防具: $eqArmors（防護点 $defNow）")
        }
        if (before.accessories != now.accessories) {
            val changedAcc = now.accessories.mapIndexedNotNull { i, a ->
                val ba = before.accessories.getOrNull(i)
                if (ba == a) null else "${a.slot}:${a.name.ifBlank { "解除" }}" + (if (a.dedicatedType.isNotBlank()) "[専用${a.dedicatedType}]" else "")
            }
            diffs.add("💍 装飾品: " + (changedAcc.take(3).joinToString("・").ifBlank { "スロット構成を変更" }))
        }

        // 騎獣・ゴーレム・従者
        val compParts = mutableListOf<String>()
        if (before.mountConfig != now.mountConfig) {
            compParts.add(
                if (!now.mountConfig.enabled) "騎獣解除"
                else if (before.mountConfig.armorItemName != now.mountConfig.armorItemName || before.mountConfig.addonItemNames != now.mountConfig.addonItemNames) "騎獣装備"
                else "騎獣(${now.mountConfig.customName.ifBlank { "契約変更" }})"
            )
        }
        if (before.golemConfig != now.golemConfig) compParts.add("ゴーレム")
        if (before.familiarConfig != now.familiarConfig) compParts.add("使い魔")
        if (before.doorImpConfig != now.doorImpConfig) compParts.add("扉の小魔")
        if (before.undeadConfig != now.undeadConfig) compParts.add("アンデッド")
        if (before.bardPets != now.bardPets) compParts.add("バード用ペット")
        if (compParts.isNotEmpty()) {
            diffs.add("🐎 騎獣・従者: ${compParts.joinToString("・")}を変更")
        }

        // 資産・名誉・言語・メモ
        if (before.money != now.money || before.exp != now.exp || before.deposit != now.deposit || before.debt != now.debt) {
            diffs.add("💰 資産・経験点: 所持金 ${fmtNum(before.money)}G→${fmtNum(now.money)}G")
        }
        if (before.honor != now.honor || before.adventurerRank != now.adventurerRank || before.honorItems != now.honorItems) {
            diffs.add("🎖 名誉点・称号ランクを更新")
        }
        if (before.languages != now.languages || before.disableAutoRaceLang != now.disableAutoRaceLang) {
            diffs.add("🗣 習得言語を更新")
        }
        if (before.itemsText != now.itemsText || before.appearanceMemo != now.appearanceMemo ||
            before.sessionHistoryText != now.sessionHistoryText || before.regulationNote != now.regulationNote
        ) {
            diffs.add("📝 所持品・設定・履歴メモを更新")
        }
        if (before.pixelIconId != now.pixelIconId) {
            diffs.add("🖼 キャラクターアイコンを変更")
        }
        return diffs
    }

    private fun guardUnsavedBefore(actionName: String, onProceed: () -> Unit) {
        if (!isDirty) {
            onProceed()
            return
        }
        val currentSnap = buildSheetFromUi()
        val changeLines = summarizeUnsavedChanges(savedBaselineSheet, currentSnap)
        if (savedBaselineSheet != null && changeLines.isEmpty()) {
            // 変更後に元の値へ戻っていて実質差分がない場合はそのままスムーズに遷移
            setDirty(false)
            onProceed()
            return
        }

        val actionLead = when {
            actionName == "画面を閉じる" -> "画面を閉じる前に"
            actionName.endsWith("る") -> "${actionName}前に"
            else -> "${actionName}の前に"
        }

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#0F172A", "#334155", 18, 1)
            setPadding(dp(16), dp(12), dp(16), dp(18))
        }
        root.addView(View(this).apply {
            background = makeModernCardBg("#475569", null, 999, 0)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
        })

        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(this).apply {
            text = "💾 未保存の編集内容（${changeLines.size}件）"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(this).apply {
            text = "未保存"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FCD34D"))
            background = makeModernCardBg("#451A03", "#F59E0B", 999, 1)
            setPadding(dp(8), dp(2), dp(8), dp(2))
        })
        root.addView(headRow)

        root.addView(TextView(this).apply {
            text = "${actionLead}、以下の編集内容を保存しますか？"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(4), 0, dp(9))
        })

        val diffCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#162032", "#334155", 12, 1)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        val shownDiffs = changeLines.take(6)
        shownDiffs.forEachIndexed { idx, line ->
            diffCard.addView(TextView(this).apply {
                text = line
                textSize = 12f
                setTextColor(Color.parseColor("#E2E8F0"))
                if (idx > 0) setPadding(0, dp(5), 0, 0)
            })
        }
        if (changeLines.size > shownDiffs.size) {
            diffCard.addView(TextView(this).apply {
                text = "…ほか ${changeLines.size - shownDiffs.size} 箇所の変更"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(5), 0, 0)
            })
        }
        root.addView(diffCard)

        // メインCTA: 保存して続行
        root.addView(TextView(this).apply {
            text = "💾 保存して続行する"
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = makeModernCardBg("#16A34A", "#4ADE80", 11, 1)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener {
                dialog.dismiss()
                saveCurrentCharacter(silent = true)
                onProceed()
            }
        })

        // サブ操作行: 破棄して続行 / キャンセル
        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        subRow.addView(TextView(this).apply {
            text = "保存せず破棄"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FCA5A5"))
            background = makeModernCardBg("#1E293B", "#7F1D1D", 10, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                dialog.dismiss()
                setDirty(false)
                onProceed()
            }
        })
        subRow.addView(TextView(this).apply {
            text = "キャンセル"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = makeModernCardBg("#1E293B", "#475569", 10, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(subRow)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheetView = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheetView != null) {
                sheetView.setBackgroundColor(Color.TRANSPARENT)
                val beh = BottomSheetBehavior.from(sheetView)
                beh.state = BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
            }
        }
        dialog.show()
    }

    private fun setupBackNavigationGuard() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                guardUnsavedBefore("画面を閉じる") {
                    isEnabled = false
                    finish()
                }
            }
        })
    }

    private fun bindViews() {
        ivCharPixelIcon = findViewById(R.id.iv_char_pixel_icon)
        tvHeaderTitle = findViewById(R.id.tv_header_title)
        tvHeaderSubtitle = findViewById(R.id.tv_header_subtitle)
        tvUnsavedBadge = findViewById(R.id.tv_unsaved_badge)
        btnCharSelect = findViewById(R.id.btn_char_select)
        scrollCharBody = findViewById(R.id.scroll_char_body)

        hsvCharSubtabs = findViewById(R.id.hsv_char_subtabs)
        tabButtons = listOf(
            findViewById(R.id.tab_btn_basic),
            findViewById(R.id.tab_btn_skills),
            findViewById(R.id.tab_btn_magic),
            findViewById(R.id.tab_btn_checks),
            findViewById(R.id.tab_btn_equip),
            findViewById(R.id.tab_btn_assets),
            findViewById(R.id.tab_btn_companions)
        )
        tabPanels = listOf(
            findViewById(R.id.panel_tab_basic),
            findViewById(R.id.panel_tab_skills),
            findViewById(R.id.panel_tab_magic),
            findViewById(R.id.panel_tab_checks),
            findViewById(R.id.panel_tab_equip),
            findViewById(R.id.panel_tab_assets),
            findViewById(R.id.panel_tab_companions)
        )
        containerMagicDynamic = findViewById(R.id.container_magic_dynamic)
        containerCompanionsDynamic = findViewById(R.id.container_companions_dynamic)
        cachedMasterMounts = db.loadMounts()
        cachedMasterGolems = db.searchMonsters(category = "ゴーレム", minLv = 0, maxLv = 25, includeDetails = true)

        containerBasicRegisteredMode = findViewById(R.id.container_basic_registered_mode)
        containerBasicCreationMode = findViewById(R.id.container_basic_creation_mode)
        btnFinishCreationRegister = findViewById(R.id.btn_finish_creation_register)
        etName = findViewById(R.id.et_char_name)
        spRacePicker = findViewById(R.id.sp_race_picker)
        btnOpenArRacePicker = findViewById(R.id.btn_open_ar_race_picker)
        btnOpenBirthPicker = findViewById(R.id.btn_open_birth_picker)
        btnOpenAbyssCursePicker = findViewById(R.id.btn_open_abyss_curse_picker)
        btnToggleRacialForm = findViewById(R.id.btn_toggle_racial_form)
        tvArRaceSummaryCard = findViewById(R.id.tv_ar_race_summary_card)
        btnRollRandomName = findViewById(R.id.btn_roll_random_name)
        btnOpenOpbWorkshop = findViewById(R.id.btn_open_opb_workshop)
        btnRestoreSwordGrace = findViewById(R.id.btn_restore_sword_grace)
        tvOpbProfileSummaryCard = findViewById(R.id.tv_opb_profile_summary_card)
        btnOpenActionCheckRoller = findViewById(R.id.btn_open_action_check_roller)
        btnOpenOpbEquipPack = findViewById(R.id.btn_open_opb_equip_pack)
        etRace = findViewById(R.id.et_char_race)
        etRaceAbility = findViewById(R.id.et_char_race_ability)
        btnToggleProfileMore = findViewById(R.id.btn_toggle_profile_more)
        layoutProfileMore = findViewById(R.id.layout_profile_more)
        etAka = findViewById(R.id.et_char_aka)
        etAkaRuby = findViewById(R.id.et_char_aka_ruby)
        etPlayer = findViewById(R.id.et_char_player)
        etGroup = findViewById(R.id.et_char_group)
        etTags = findViewById(R.id.et_char_tags)
        etAge = findViewById(R.id.et_char_age)
        etGender = findViewById(R.id.et_char_gender)
        etSin = findViewById(R.id.et_char_sin)
        etBirth = findViewById(R.id.et_char_birth)
        etFaith = findViewById(R.id.et_char_faith)

        etTec = findViewById(R.id.et_stt_tec)
        etPhy = findViewById(R.id.et_stt_phy)
        etSpi = findViewById(R.id.et_stt_spi)
        tvLblA = findViewById(R.id.tv_lbl_a)
        tvLblB = findViewById(R.id.tv_lbl_b)
        tvLblC = findViewById(R.id.tv_lbl_c)
        tvLblD = findViewById(R.id.tv_lbl_d)
        tvLblE = findViewById(R.id.tv_lbl_e)
        tvLblF = findViewById(R.id.tv_lbl_f)
        etA = findViewById(R.id.et_stt_a)
        etB = findViewById(R.id.et_stt_b)
        etC = findViewById(R.id.et_stt_c)
        etD = findViewById(R.id.et_stt_d)
        etE = findViewById(R.id.et_stt_e)
        etF = findViewById(R.id.et_stt_f)
        etGrowA = findViewById(R.id.et_grow_a)
        etGrowB = findViewById(R.id.et_grow_b)
        etGrowC = findViewById(R.id.et_grow_c)
        etGrowD = findViewById(R.id.et_grow_d)
        etGrowE = findViewById(R.id.et_grow_e)
        etGrowF = findViewById(R.id.et_grow_f)
        etAddA = findViewById(R.id.et_add_a)
        etAddB = findViewById(R.id.et_add_b)
        etAddC = findViewById(R.id.et_add_c)
        etAddD = findViewById(R.id.et_add_d)
        etAddE = findViewById(R.id.et_add_e)
        etAddF = findViewById(R.id.et_add_f)

        tvBaseDex = findViewById(R.id.tv_base_dex)
        tvBaseAgi = findViewById(R.id.tv_base_agi)
        tvBaseStr = findViewById(R.id.tv_base_str)
        tvBaseVit = findViewById(R.id.tv_base_vit)
        tvBaseInt = findViewById(R.id.tv_base_int)
        tvBaseMnd = findViewById(R.id.tv_base_mnd)
        tvBonusDex = findViewById(R.id.tv_bonus_dex)
        tvBonusAgi = findViewById(R.id.tv_bonus_agi)
        tvBonusStr = findViewById(R.id.tv_bonus_str)
        tvBonusVit = findViewById(R.id.tv_bonus_vit)
        tvBonusInt = findViewById(R.id.tv_bonus_int)
        tvBonusMnd = findViewById(R.id.tv_bonus_mnd)

        tvPtBase = findViewById(R.id.tv_pt_base)
        tvPtAf = findViewById(R.id.tv_pt_af)
        tvGrowSum = findViewById(R.id.tv_grow_sum)
        spPointBuyMode = findViewById(R.id.sp_point_buy_mode)
        layoutEtPad = findViewById(R.id.layout_et_pad)
        tvGlobalAtBanner = findViewById(R.id.tv_global_at_banner)

        tvFormulaVitRes = findViewById(R.id.tv_formula_vit_res)
        etVitResistAdd = findViewById(R.id.et_vit_resist_add)
        tvTotalVitRes = findViewById(R.id.tv_total_vit_res)
        tvFormulaHp = findViewById(R.id.tv_formula_hp)
        etHpAdd = findViewById(R.id.et_hp_add)
        tvTotalHp = findViewById(R.id.tv_total_hp)
        tvFormulaMndRes = findViewById(R.id.tv_formula_mnd_res)
        etMndResistAdd = findViewById(R.id.et_mnd_resist_add)
        tvTotalMndRes = findViewById(R.id.tv_total_mnd_res)
        tvFormulaMp = findViewById(R.id.tv_formula_mp)
        etMpAdd = findViewById(R.id.et_mp_add)
        tvTotalMp = findViewById(R.id.tv_total_mp)
        tvExpRemainSummary = findViewById(R.id.tv_exp_remain_summary)
        etExp = findViewById(R.id.et_char_exp)
        btnGainExpBasic = findViewById(R.id.btn_gain_exp_basic)
        tvAdvLevelBig = findViewById(R.id.tv_adv_level_big)

        tvSkillsExpHeader = findViewById(R.id.tv_skills_exp_header)
        tvSkillsExpBreakdown = findViewById(R.id.tv_skills_exp_breakdown)
        btnGainExpSkills = findViewById(R.id.btn_gain_exp_skills)
        btnToggleUnlearnedSkills = findViewById(R.id.btn_toggle_unlearned_skills)
        tvCatWarriorSummary = findViewById(R.id.tv_cat_warrior_summary)
        tvCatMagicSummary = findViewById(R.id.tv_cat_magic_summary)
        tvCatOtherSummary = findViewById(R.id.tv_cat_other_summary)
        containerSkillsWarrior = findViewById(R.id.container_skills_warrior)
        containerSkillsMagic = findViewById(R.id.container_skills_magic)
        containerSkillsOther = findViewById(R.id.container_skills_other)
        tvCommonSkillTotal = findViewById(R.id.tv_common_skill_total)
        containerCommonSkills = findViewById(R.id.container_common_skills)

        cbShowUnmetLevel = findViewById(R.id.cb_show_unmet_level)
        cbAllowVagrant = findViewById(R.id.cb_allow_vagrant)
        cbShowAllFeatLevels = findViewById(R.id.cb_show_all_feat_levels)
        pillToggleUnmetLevel = findViewById(R.id.pill_toggle_unmet_level)
        pillToggleAllowVagrant = findViewById(R.id.pill_toggle_allow_vagrant)
        pillToggleAllFeatLevels = findViewById(R.id.pill_toggle_all_feat_levels)
        cachedMasterFeatsByName = db.searchFeats("").associateBy { it.name.removePrefix("《").removeSuffix("》").trim() }
        cachedMasterArtsByName = db.searchArts("").associateBy { it.name.removePrefix("【").removeSuffix("】").trim() }
        containerFeatSlots = findViewById(R.id.container_feat_slots)
        tvAutoFeatsBox = findViewById(R.id.tv_auto_feats_box)
        containerArtSlots = findViewById(R.id.container_art_slots)
        etMysticArts = findViewById(R.id.et_mystic_arts)
        etStatusEffects = findViewById(R.id.et_status_effects)

        tvMonsterLoreDetail = findViewById(R.id.tv_monster_lore_detail)
        tvMonsterLoreBase = findViewById(R.id.tv_monster_lore_base)
        etMonsterLoreAdd = findViewById(R.id.et_monster_lore_add)
        tvMonsterLoreTotal = findViewById(R.id.tv_monster_lore_total)
        tvInitiativeDetail = findViewById(R.id.tv_initiative_detail)
        tvInitiativeBase = findViewById(R.id.tv_initiative_base)
        etInitiativeAdd = findViewById(R.id.et_initiative_add)
        tvInitiativeTotal = findViewById(R.id.tv_initiative_total)
        tvLimitMove = findViewById(R.id.tv_limit_move)
        tvNormalMoveBase = findViewById(R.id.tv_normal_move_base)
        etMobilityAdd = findViewById(R.id.et_mobility_add)
        tvNormalMoveTotal = findViewById(R.id.tv_normal_move_total)
        tvDashMove = findViewById(R.id.tv_dash_move)
        etPackTecAdd = findViewById(R.id.et_pack_tec_add)
        etPackAgiAdd = findViewById(R.id.et_pack_agi_add)
        etPackObsAdd = findViewById(R.id.et_pack_obs_add)
        etPackKnoAdd = findViewById(R.id.et_pack_kno_add)
        containerPackageRows = findViewById(R.id.container_package_rows)
        tvMagicPowerList = findViewById(R.id.tv_magic_power_list)

        tvLangLearnHint = findViewById(R.id.tv_lang_learn_hint)
        containerRaceLanguages = findViewById(R.id.container_race_languages)
        containerCustomLanguages = findViewById(R.id.container_custom_languages)
        cbDisableAutoLang = findViewById(R.id.cb_disable_auto_lang)

        tvEquipLivePreview = findViewById(R.id.tv_equip_live_preview)
        containerEquipKpiDashboard = findViewById(R.id.container_equip_kpi_dashboard)
        cbPhysFang = findViewById(R.id.cb_phys_fang)
        cbPhysTail = findViewById(R.id.cb_phys_tail)
        pillTogglePhysFang = findViewById(R.id.pill_toggle_phys_fang)
        pillTogglePhysTail = findViewById(R.id.pill_toggle_phys_tail)
        tvEquipRuleAudit = findViewById(R.id.tv_equip_rule_audit)
        containerWeapons = findViewById(R.id.container_weapons)
        containerArmors = findViewById(R.id.container_armors)
        containerArmorCombos = findViewById(R.id.container_armor_combos)
        containerAccessories = findViewById(R.id.container_accessories)

        tvAssetsExpSummary = findViewById(R.id.tv_assets_exp_summary)
        tvAssetsExpBreakdown = findViewById(R.id.tv_assets_exp_breakdown)
        btnGainExpAssets = findViewById(R.id.btn_gain_exp_assets)
        btnAdjustMoneyAssets = findViewById(R.id.btn_adjust_money_assets)
        btnEditInitialReg = findViewById(R.id.btn_edit_initial_reg)
        btnToggleAssetLog = findViewById(R.id.btn_toggle_asset_log)
        layoutAssetLogAccordion = findViewById(R.id.layout_asset_log_accordion)
        containerAssetLogs = findViewById(R.id.container_asset_logs)
        etMoney = findViewById(R.id.et_char_money)
        etDeposit = findViewById(R.id.et_char_deposit)
        etDebt = findViewById(R.id.et_char_debt)
        containerOwnedInventory = findViewById(R.id.container_owned_inventory)
        etItems = findViewById(R.id.et_items)
        tvHonorSummary = findViewById(R.id.tv_honor_summary)
        etHonor = findViewById(R.id.et_char_honor)
        etDishonorOffset = findViewById(R.id.et_dishonor_offset)
        etDishonor = findViewById(R.id.et_char_dishonor)
        spAdventurerRank = findViewById(R.id.sp_adventurer_rank)
        spBarbarosRank = findViewById(R.id.sp_barbaros_rank)
        containerHonorItems = findViewById(R.id.container_honor_items)
        etRegNote = findViewById(R.id.et_char_reg_note)
        etAppearanceMemo = findViewById(R.id.et_appearance_memo)
        etSessionHistory = findViewById(R.id.et_session_history)
    }

    private fun setupTabs() {
        tabButtons.forEachIndexed { index, tabView ->
            tabView.setOnClickListener { switchTab(index) }
        }
    }

    private fun renderMagicSubTabUi(sheet: CharacterSheet) {
        if (!::containerMagicDynamic.isInitialized) return
        CharacterMagicTabRenderer.renderMagicSubTab(
            ctx = this,
            container = containerMagicDynamic,
            sheet = sheet,
            onJumpToSkillsTab = { switchTab(TAB_INDEX_SKILLS) },
            onOpenMagicShop = { openShopForCurrentCharacter("skill_item") }
        )
    }

    private fun switchTab(index: Int) {
        val safeIdx = index.coerceIn(0, tabButtons.lastIndex)
        activeTabIndex = safeIdx
        val primaryColor = ContextCompat.getColor(this, R.color.text_primary)
        val secondaryColor = ContextCompat.getColor(this, R.color.text_secondary)
        tabButtons.forEachIndexed { i, tv ->
            val active = i == safeIdx
            tv.setBackgroundResource(if (active) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
            tv.setTextColor(if (active) primaryColor else secondaryColor)
            tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        tabPanels.forEachIndexed { i, panel ->
            panel.visibility = if (i == safeIdx) View.VISIBLE else View.GONE
        }
        if (safeIdx == TAB_INDEX_MAGIC) {
            renderMagicSubTabUi(buildSheetFromUi())
        }
        tabButtons.getOrNull(safeIdx)?.let { activeBtn ->
            hsvCharSubtabs.post {
                val sx = (activeBtn.left - (hsvCharSubtabs.width - activeBtn.width) / 2).coerceAtLeast(0)
                hsvCharSubtabs.smoothScrollTo(sx, 0)
            }
        }
        scrollCharBody.post { scrollCharBody.scrollTo(0, 0) }
    }

    private fun currentMatchedVariant(): ArcaneRelicRaceCatalog.PlayableRaceVariant? =
        ArcaneRelicRaceCatalog.findVariant(etRace.text.toString(), etRaceAbility.text.toString())

    private fun currentMatchedMasterRace(): MasterRace? {
        val typedRace = etRace.text.toString().trim()
        currentMatchedVariant()?.let { v ->
            races.firstOrNull { it.id == v.parentRaceId }?.let { return it }
        }
        races.firstOrNull { it.name == typedRace }?.let { return it }
        races.firstOrNull { typedRace.contains(it.name) }?.let { return it }
        return races.getOrNull(spRacePicker.selectedItemPosition)
    }

    private fun setupSpinnersAndAutoComplete() {
        val raceLabels = races.map { "${it.name} (技${it.baseTec}/体${it.basePhy}/心${it.baseSpi})" }
            .ifEmpty { listOf("人間 (技7/体7/心7)") }
        spRacePicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, raceLabels)
        spRacePicker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                races.getOrNull(position)?.let { r ->
                    if (etRace.text.toString().isBlank()) etRace.setText(r.name)
                    renderRaceLanguagesSection()
                    recalculateAll()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spPointBuyMode.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("2.5式(ET)", "2.5式(ET/冒険者生)")
        )
        spPointBuyMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spAdventurerRank.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Sw25Calc.ADVENTURER_RANKS.map { (name, pt) ->
                if (name.isEmpty()) "なし (0点)" else "$name (${pt}点)"
            }
        )
        spAdventurerRank.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spBarbarosRank.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Sw25Calc.BARBAROS_RANKS.map { (name, pt) ->
                if (name.isEmpty()) "なし (0点)" else "$name (${pt}点)"
            }
        )
        spBarbarosRank.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        if (godNames.isNotEmpty()) {
            val godMaxims = db.loadGodEtMaximsMap()
            etFaith.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, godNames))
            etFaith.setOnClickListener { etFaith.showDropDown() }
            etFaith.setOnItemClickListener { _, _, position, _ ->
                val picked = etFaith.adapter?.getItem(position)?.toString().orEmpty()
                val maxims = godMaxims[picked] ?: godMaxims.entries.firstOrNull { picked.contains(it.key) || it.key.contains(picked) }?.value
                if (!maxims.isNullOrEmpty()) {
                    Toast.makeText(this, "🙏 ${picked}の格言(ET): ${maxims.first()}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // =========================================================================
    // Tab 1: 27冒険者技能リスト ＆ 一般技能動的行
    // =========================================================================
    private fun buildAdventurerSkillRows() {
        containerSkillsWarrior.removeAllViews()
        containerSkillsMagic.removeAllViews()
        containerSkillsOther.removeAllViews()
        skillRowHolders.clear()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        CharacterSheet.SKILL_DEFS.forEach { def ->
            skillLevels[def.key] = 0

            val rowWrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val mainLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val badge = TextView(this).apply {
                text = def.expTable
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (def.expTable == "A") colorAmber else colorGreen)
                setBackgroundResource(R.drawable.bg_input_box)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(7) }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvTitle = TextView(this).apply {
                text = def.name
                textSize = 13.5f
                setTextColor(colorSecondary)
            }
            val tvRestriction = TextView(this).apply {
                text = " ※種族制限"
                textSize = 9.5f
                setTextColor(colorAmber)
                visibility = View.GONE
            }
            titleLine.addView(tvTitle)
            titleLine.addView(tvRestriction)

            val tvSubInfo = TextView(this).apply {
                text = "Lv1習得: ${if (def.expTable == "A") "1,000" else "500"}点"
                textSize = 10f
                setTextColor(colorSecondary)
            }
            textCol.addView(titleLine)
            textCol.addView(tvSubInfo)

            val btnMinus = TextView(this).apply {
                text = "－"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(34))
                setOnClickListener {
                    val cur = skillLevels[def.key] ?: 0
                    if (cur > 0) {
                        skillLevels[def.key] = cur - 1
                        setDirty(true)
                        renderFeatAndArtSlotsSection()
                        recalculateAll()
                    }
                }
            }

            val tvLevel = TextView(this).apply {
                text = "0"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorSecondary)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(34))
                setOnClickListener {
                    val blockedKeys = ArcaneRelicRaceCatalog.unselectableSkillKeysForRace(
                        etRace.text.toString(), etRaceAbility.text.toString()
                    )
                    if (def.key in blockedKeys && (skillLevels[def.key] ?: 0) == 0) {
                        Toast.makeText(
                            this@CharacterActivity,
                            "「${etRace.text}」は種族制限により「${def.name}」技能を選択・習得できません",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setOnClickListener
                    }
                    val curLv = skillLevels[def.key] ?: 0
                    val curCost = Sw25Calc.cumulativeExp(def.expTable, curLv)
                    val rem = buildSheetFromUi().remainingExp()
                    val options = (0..15).map { lv ->
                        val cost = Sw25Calc.cumulativeExp(def.expTable, lv)
                        val diff = cost - curCost
                        val status = when {
                            lv == curLv -> " [現在]"
                            lv < curLv -> " (+${fmtNum(-diff)}返還)"
                            diff <= rem -> " [▲習得可 / 要+${fmtNum(diff)}]"
                            else -> " [🔒あと${fmtNum(diff - rem)}点不足]"
                        }
                        "Lv.$lv （累計 ${fmtNum(cost)} 点）$status"
                    }.toTypedArray()
                    StyledChoiceDialog.Builder(this@CharacterActivity)
                        .setTitle("${def.name} のレベルを選択（残EXP: ${fmtNum(rem)}点）")
                        .setItems(options) { _, which ->
                            val targetCost = Sw25Calc.cumulativeExp(def.expTable, which)
                            val needed = targetCost - curCost
                            if (which > curLv && needed > rem) {
                                Toast.makeText(
                                    this@CharacterActivity,
                                    "経験点が ${fmtNum(needed - rem)} 点不足しています（必要: +${fmtNum(needed)}点 / 残EXP: ${fmtNum(rem)}点）。「＋経験点獲得」から追加してください。",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@setItems
                            }
                            skillLevels[def.key] = which
                            setDirty(true)
                            renderFeatAndArtSlotsSection()
                            recalculateAll()
                        }
                        .show()
                }
            }

            val btnPlus = TextView(this).apply {
                text = "＋"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorBlue)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(34))
                setOnClickListener {
                    val blockedKeys = ArcaneRelicRaceCatalog.unselectableSkillKeysForRace(
                        etRace.text.toString(), etRaceAbility.text.toString()
                    )
                    if (def.key in blockedKeys) {
                        Toast.makeText(
                            this@CharacterActivity,
                            "「${etRace.text}」は種族制限により「${def.name}」技能を選択・習得できません",
                            Toast.LENGTH_LONG
                        ).show()
                        return@setOnClickListener
                    }
                    val cur = skillLevels[def.key] ?: 0
                    if (cur < 15) {
                        val needed = Sw25Calc.nextLevelDiffExp(def.expTable, cur) ?: 0
                        val rem = buildSheetFromUi().remainingExp()
                        if (needed > rem) {
                            Toast.makeText(
                                this@CharacterActivity,
                                "経験点が ${fmtNum(needed - rem)} 点不足しています（Lv.${cur + 1}に +${fmtNum(needed)}点必要 / 残EXP: ${fmtNum(rem)}点）",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@setOnClickListener
                        }
                        skillLevels[def.key] = cur + 1
                        setDirty(true)
                        renderFeatAndArtSlotsSection()
                        recalculateAll()
                    }
                }
            }

            mainLine.addView(badge)
            mainLine.addView(textCol)
            mainLine.addView(btnMinus)
            mainLine.addView(tvLevel)
            mainLine.addView(btnPlus)
            rowWrapper.addView(mainLine)

            var priestFaithInput: AutoCompleteTextView? = null
            if (def.key == "lvPri") {
                val faithRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                val lbl = TextView(this).apply {
                    text = "信仰神格:"
                    textSize = 10.5f
                    setTextColor(colorSecondary)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                }
                val ac = AutoCompleteTextView(this).apply {
                    hint = "タップで神格候補（例: “太陽神”ティダン）"
                    textSize = 11.5f
                    setSingleLine(true)
                    setTextColor(colorPrimary)
                    setHintTextColor(colorSecondary)
                    setBackgroundResource(R.drawable.bg_input_box)
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    threshold = 1
                    layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
                    if (godNames.isNotEmpty()) {
                        setAdapter(ArrayAdapter(this@CharacterActivity, android.R.layout.simple_dropdown_item_1line, godNames))
                        setOnClickListener { showDropDown() }
                    }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            if (isBindingUi || isSyncingFaith) return
                            isSyncingFaith = true
                            val v = s?.toString() ?: ""
                            if (etFaith.text.toString() != v) etFaith.setText(v)
                            isSyncingFaith = false
                            setDirty(true)
                        }
                    })
                }
                faithRow.addView(lbl)
                faithRow.addView(ac)
                rowWrapper.addView(faithRow)
                priestFaithInput = ac
            }

            skillRowHolders[def.key] = SkillRowHolder(def, rowWrapper, tvTitle, tvRestriction, tvSubInfo, tvLevel, priestFaithInput)
            when (def.category) {
                CharacterSheet.CAT_WARRIOR -> containerSkillsWarrior.addView(rowWrapper)
                CharacterSheet.CAT_MAGIC -> containerSkillsMagic.addView(rowWrapper)
                else -> containerSkillsOther.addView(rowWrapper)
            }
        }

        fun bindCategoryCollapse(headerId: Int, container: LinearLayout) {
            findViewById<LinearLayout>(headerId).setOnClickListener {
                container.visibility = if (container.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        bindCategoryCollapse(R.id.header_cat_warrior, containerSkillsWarrior)
        bindCategoryCollapse(R.id.header_cat_magic, containerSkillsMagic)
        bindCategoryCollapse(R.id.header_cat_other, containerSkillsOther)
    }

    private fun renderCommonSkillRows() {
        containerCommonSkills.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (commonSkillItems.isEmpty()) {
            containerCommonSkills.addView(TextView(this).apply {
                text = "一般技能は未登録です（「＋ 行追加」で追加）"
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            })
        } else {
            commonSkillItems.forEachIndexed { idx, item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                val nameInput = AutoCompleteTextView(this).apply {
                    setText(item.name, false)
                    hint = "一般技能名（例: コック）"
                    textSize = 12f
                    setSingleLine(true)
                    setTextColor(colorPrimary)
                    setHintTextColor(colorSecondary)
                    setBackgroundResource(R.drawable.bg_input_box)
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                    threshold = 1
                    layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) }
                    if (generalSkillNames.isNotEmpty()) {
                        setAdapter(ArrayAdapter(this@CharacterActivity, android.R.layout.simple_dropdown_item_1line, generalSkillNames))
                        setOnClickListener { showDropDown() }
                    }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            item.name = s?.toString()?.trim() ?: ""
                            if (!isBindingUi) setDirty(true)
                            updateCommonSkillTotalLabel()
                        }
                    })
                }
                val tvLv = TextView(this).apply {
                    text = item.level.toString()
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorPrimary)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(30), dp(32))
                }
                val btnMinus = TextView(this).apply {
                    text = "－"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorPrimary)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_stepper_btn)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
                    setOnClickListener {
                        if (item.level > 1) {
                            item.level -= 1
                            tvLv.text = item.level.toString()
                            setDirty(true)
                            updateCommonSkillTotalLabel()
                        }
                    }
                }
                val btnPlus = TextView(this).apply {
                    text = "＋"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorBlue)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_stepper_btn)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(4) }
                    setOnClickListener {
                        val totalNow = commonSkillItems.filter { it.name.isNotBlank() || it === item }.sumOf { it.level }
                        when {
                            item.level >= 5 -> Toast.makeText(this@CharacterActivity, "ET規則: 1つの一般技能の上限は5レベルです", Toast.LENGTH_SHORT).show()
                            totalNow >= 10 -> Toast.makeText(this@CharacterActivity, "ET規則: 一般技能の合計レベル上限は10レベルです", Toast.LENGTH_SHORT).show()
                            else -> {
                                item.level += 1
                                tvLv.text = item.level.toString()
                                setDirty(true)
                                updateCommonSkillTotalLabel()
                            }
                        }
                    }
                }
                val btnDel = TextView(this).apply {
                    text = "✕"
                    textSize = 13f
                    setTextColor(colorRed)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_input_box)
                    layoutParams = LinearLayout.LayoutParams(dp(30), dp(32))
                    setOnClickListener {
                        commonSkillItems.removeAt(idx)
                        setDirty(true)
                        renderCommonSkillRows()
                    }
                }
                row.addView(nameInput)
                row.addView(btnMinus)
                row.addView(tvLv)
                row.addView(btnPlus)
                row.addView(btnDel)
                containerCommonSkills.addView(row)
            }
        }
        updateCommonSkillTotalLabel()
    }

    private fun updateCommonSkillTotalLabel() {
        val total = commonSkillItems.filter { it.name.isNotBlank() }.sumOf { it.level }
        val overIndividual = commonSkillItems.any { it.name.isNotBlank() && it.level > 5 }
        tvCommonSkillTotal.text = "合計: $total / 10" + if (overIndividual) " (⚠単体Lv5超)" else ""
        tvCommonSkillTotal.setTextColor(
            ContextCompat.getColor(
                this,
                if (total > 10 || overIndividual) R.color.accent_red else R.color.accent_green
            )
        )
    }

    private fun makeModernCardBg(fillHex: String, strokeHex: String? = null, radiusDp: Int = 11, strokeDp: Int = 1): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) {
                setStroke(dp(strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
            }
        }

    private fun refreshModernTogglePillsUi() {
        fun styleTogglePill(tv: TextView, active: Boolean, activeBg: String, activeStroke: String, activeFg: String, baseLabel: String) {
            tv.text = if (active) "✓ $baseLabel" else baseLabel
            tv.setTextColor(Color.parseColor(if (active) activeFg else "#94A3B8"))
            tv.background = makeModernCardBg(
                fillHex = if (active) activeBg else "#1E293B",
                strokeHex = if (active) activeStroke else "#334155",
                radiusDp = 999,
                strokeDp = 1
            )
        }
        styleTogglePill(pillToggleUnmetLevel, cbShowUnmetLevel.isChecked, "#451A03", "#F59E0B", "#FDE68A", "🔒条件未達表示")
        styleTogglePill(pillToggleAllowVagrant, cbAllowVagrant.isChecked, "#064E3B", "#10B981", "#A7F3D0", "🦅ヴァグランツ")
        styleTogglePill(pillToggleAllFeatLevels, cbShowAllFeatLevels.isChecked, "#0C4A6E", "#38BDF8", "#BAE6FD", "📋Lv15全枠")
        styleTogglePill(pillTogglePhysFang, cbPhysFang.isChecked, "#3B1D0A", "#F59E0B", "#FDE68A", "🦷特徴:牙")
        styleTogglePill(pillTogglePhysTail, cbPhysTail.isChecked, "#064E3B", "#10B981", "#A7F3D0", "🦎特徴:尻尾")
    }

    private fun showModernNoteEditorDialog(
        title: String,
        initialValue: String,
        hintText: String,
        quickPresets: List<String>,
        onSaved: (String) -> Unit
    ) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        val input = EditText(this).apply {
            setText(initialValue)
            hint = hintText
            textSize = 13f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(this@CharacterActivity, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(this@CharacterActivity, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        wrap.addView(input)

        if (quickPresets.isNotEmpty()) {
            wrap.addView(TextView(this).apply {
                text = "ワンタップ追記タグ:"
                textSize = 10.5f
                setTextColor(ContextCompat.getColor(this@CharacterActivity, R.color.text_secondary))
                setPadding(0, dp(8), 0, dp(4))
            })
            quickPresets.chunked(3).forEach { chunk ->
                val pRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(4)
                    }
                }
                chunk.forEach { tag ->
                    pRow.addView(TextView(this).apply {
                        text = "＋$tag"
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#BAE6FD"))
                        background = makeModernCardBg("#1E293B", "#38BDF8", 999, 1)
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(5)
                        }
                        setOnClickListener {
                            val cur = input.text?.toString()?.trim().orEmpty()
                            val next = if (cur.isEmpty()) tag else if (cur.contains(tag)) cur else "$cur $tag"
                            input.setText(next)
                            input.setSelection(next.length)
                        }
                    })
                }
                wrap.addView(pRow)
            }
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton("反映") { _, _ ->
                onSaved(input.text?.toString()?.trim().orEmpty())
            }
            .setNeutralButton("クリア") { _, _ ->
                onSaved("")
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // Tab 2: 戦闘特技枠ピッカー・練技等ピッカー・言語チェック行（v23現代的カードUI）
    // =========================================================================
    private fun renderFeatAndArtSlotsSection() {
        containerFeatSlots.removeAllViews()
        containerArtSlots.removeAllViews()
        refreshModernTogglePillsUi()

        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val advLv = skillLevels.values.maxOrNull() ?: 0
        val showAll = cbShowAllFeatLevels.isChecked
        val maxTargetLv = if (showAll) maxOf(15, advLv) else advLv

        val activeFeatSlots = mutableListOf<Triple<String, String, Boolean>>() // key, label, onlyDecl
        CharacterSheet.FEAT_SLOT_LEVELS.forEach { lv ->
            if (lv <= maxTargetLv) {
                val suffix = if (lv > advLv) "(予定)" else ""
                activeFeatSlots.add(Triple(lv.toString(), "Lv.$lv 特技$suffix", false))
            }
        }
        if ((skillLevels["lvBat"] ?: 0) >= 1) {
            activeFeatSlots.add(Triple("bat", "舞闘追加(宣言)", true))
        }

        if (activeFeatSlots.isEmpty()) {
            containerFeatSlots.addView(TextView(this).apply {
                text = "冒険者技能を Lv.1 以上習得すると戦闘特技の習得枠が出現します"
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(6), dp(4), dp(6))
            })
        }

        activeFeatSlots.forEach { (slotKey, slotLabel, onlyDecl) ->
            val rawCurrentFeat = featSlotValues[slotKey] ?: ""
            val upgradedDisplay = if (slotKey == "bat" && rawCurrentFeat.isNotBlank()) {
                val upg = Sw25Calc.upgradeBattleDancerExtraFeat(rawCurrentFeat, advLv)
                if (upg != rawCurrentFeat) "$upg（基礎:$rawCurrentFeat）" else upg
            } else rawCurrentFeat

            val slotReqLv = slotKey.toIntOrNull() ?: maxOf(1, advLv)
            val isFuturePlan = slotKey.toIntOrNull()?.let { it > advLv } == true
            val hasFeat = rawCurrentFeat.isNotBlank()
            val cleanLookupName = rawCurrentFeat.removePrefix("《").removeSuffix("》").trim()
            val matchedMf = if (hasFeat) {
                cachedMasterFeatsByName[cleanLookupName]
                    ?: cachedMasterFeatsByName.entries.firstOrNull {
                        it.key.contains("*") && cleanLookupName.startsWith(it.key.substringBefore("*").substringBefore("＊"))
                    }?.value
            } else null

            val openPicker = {
                val snap = buildSheetFromUi()
                val otherPicked = activeFeatSlots
                    .filter { it.first != slotKey }
                    .mapNotNull { featSlotValues[it.first]?.takeIf { s -> s.isNotBlank() } }
                    .toSet()
                CharacterPickers.showFeatSlotPicker(
                    context = this@CharacterActivity,
                    db = db,
                    sheet = snap,
                    slotTitle = slotLabel,
                    currentValue = featSlotValues[slotKey] ?: "",
                    onlyDeclaration = onlyDecl,
                    slotLevel = slotReqLv,
                    alreadyPickedFeats = otherPicked,
                    isBattleDancerExtraSlot = (slotKey == "bat")
                ) { picked ->
                    if (picked.isBlank()) featSlotValues.remove(slotKey) else featSlotValues[slotKey] = picked
                    setDirty(true)
                    renderFeatAndArtSlotsSection()
                    recalculateAll()
                }
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg(
                    fillHex = if (hasFeat) "#1E293B" else "#111827",
                    strokeHex = when {
                        hasFeat && (onlyDecl || matchedMf?.featType == "declaration") -> "#D97706"
                        hasFeat -> "#0284C7"
                        isFuturePlan -> "#334155"
                        else -> "#38BDF8"
                    },
                    radiusDp = 11,
                    strokeDp = 1
                )
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
                setOnClickListener { openPicker() }
            }

            val r1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val slotShortBadge = when {
                slotKey == "bat" -> "舞闘枠"
                isFuturePlan -> "Lv.$slotKey 予定"
                else -> "Lv.$slotKey"
            }
            r1.addView(TextView(this).apply {
                text = slotShortBadge
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (onlyDecl) "#FDE68A" else if (isFuturePlan) "#94A3B8" else "#E0F2FE"))
                background = makeModernCardBg(if (onlyDecl) "#78350F" else if (isFuturePlan) "#1E293B" else "#0369A1", null, 7, 0)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                }
            })

            if (hasFeat) {
                val isDecl = matchedMf?.featType == "declaration" || onlyDecl
                r1.addView(TextView(this).apply {
                    text = if (isDecl) "⚡宣言" else "🛡常時"
                    textSize = 9.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (isDecl) "#FCD34D" else "#6EE7B7"))
                    background = makeModernCardBg(if (isDecl) "#451A03" else "#064E3B", null, 999, 0)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    }
                })
            }

            r1.addView(TextView(this).apply {
                text = if (hasFeat) {
                    if (upgradedDisplay.startsWith("《")) upgradedDisplay else "《$upgradedDisplay》"
                } else {
                    if (onlyDecl) "＋ タップして宣言特技を習得" else "＋ タップして戦闘特技を習得"
                }
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasFeat) "#F8FAFC" else "#38BDF8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            r1.addView(TextView(this).apply {
                text = if (hasFeat) "変更 ▸" else "選択 ▸"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasFeat) "#CBD5E1" else "#BAE6FD"))
                background = makeModernCardBg("#0F172A", "#475569", 999, 1)
                setPadding(dp(8), dp(3), dp(8), dp(3))
            })
            card.addView(r1)

            val summaryLine = matchedMf?.description?.lineSequence()?.firstOrNull()?.trim().orEmpty()
            if (hasFeat && summaryLine.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = summaryLine
                    textSize = 11f
                    maxLines = 2
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(dp(2), dp(4), dp(2), 0)
                })
            }
            containerFeatSlots.addView(card)
        }

        // 練技・呪歌/終律・騎芸・賦術・鼓咆/陣率・相域 スロット（現代的カードUI）
        data class ArtSkillRule(val artKey: String, val skillKey: String, val displayTitle: String, val icon: String)
        val artRules = listOf(
            ArtSkillRule("練技", "lvEnh", "練技（エンハンサー）", "🔥"),
            ArtSkillRule("呪歌", "lvBar", "呪歌／終律（バード）", "🎵"),
            ArtSkillRule("騎芸", "lvRid", "騎芸（ライダー）", "🐎"),
            ArtSkillRule("賦術", "lvAlc", "賦術（アルケミスト）", "🧪"),
            ArtSkillRule("鼓咆", "lvWar", "鼓咆／陣率（ウォーリーダー）", "🚩"),
            ArtSkillRule("相域", "lvGeo", "相域（ジオマンサー）", "🧭")
        )

        val activeFeatTextNow = activeFeatSlots.mapNotNull { featSlotValues[it.first] }.joinToString("\n")
        val extraSongSlots = when {
            activeFeatTextNow.contains("呪歌追加Ⅲ") || activeFeatTextNow.contains("呪歌追加III") -> 3
            activeFeatTextNow.contains("呪歌追加Ⅱ") || activeFeatTextNow.contains("呪歌追加II") -> 2
            activeFeatTextNow.contains("呪歌追加Ⅰ") || activeFeatTextNow.contains("呪歌追加I") || activeFeatTextNow.contains("呪歌追加") -> 1
            else -> 0
        }
        val extraCommandSlots = when {
            activeFeatTextNow.contains("鼓咆陣率追加Ⅲ") || activeFeatTextNow.contains("鼓咆陣率追加III") -> 3
            activeFeatTextNow.contains("鼓咆陣率追加Ⅱ") || activeFeatTextNow.contains("鼓咆陣率追加II") -> 2
            activeFeatTextNow.contains("鼓咆陣率追加Ⅰ") || activeFeatTextNow.contains("鼓咆陣率追加I") || activeFeatTextNow.contains("鼓咆陣率追加") -> 1
            else -> 0
        }

        var anyArtRendered = false
        artRules.forEach { rule ->
            val skLv = skillLevels[rule.skillKey] ?: 0
            if (skLv <= 0) {
                artSlotValues.remove(rule.artKey)
                return@forEach
            }
            val bonusSlots = when (rule.artKey) {
                "呪歌" -> extraSongSlots
                "鼓咆" -> extraCommandSlots
                else -> 0
            }
            val slotCount = skLv + bonusSlots
            val savedList = artSlotValues.getOrPut(rule.artKey) { mutableListOf() }
            while (savedList.size < slotCount) savedList.add("")
            while (savedList.size > slotCount) savedList.removeAt(savedList.lastIndex)

            anyArtRendered = true
            val bonusNote = if (bonusSlots > 0) "［基本${skLv}+追加${bonusSlots}］" else ""
            containerArtSlots.addView(TextView(this).apply {
                text = "${rule.icon} ${rule.displayTitle}  （Lv.$skLv ／ 全${slotCount}枠$bonusNote）"
                textSize = 11.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                setPadding(dp(2), dp(8), dp(2), dp(3))
            })

            for (idx in 0 until slotCount) {
                val curArt = savedList.getOrNull(idx) ?: ""
                val unlockLv = if (idx < skLv) (idx + 1) else skLv
                val slotTitle = if (idx < skLv) "Lv.${idx + 1}枠" else "追加#${idx - skLv + 1}"
                val hasArt = curArt.isNotBlank()
                val cleanArt = curArt.removePrefix("【").removeSuffix("】").trim()
                val matchedMa = if (hasArt) cachedMasterArtsByName[cleanArt] else null

                val openArtPicker = {
                    val otherArts = savedList.withIndex()
                        .filter { it.index != idx && it.value.isNotBlank() }
                        .map { it.value }
                        .toSet()
                    CharacterPickers.showArtSlotPicker(
                        context = this@CharacterActivity,
                        db = db,
                        artCategoryKey = rule.artKey,
                        skillLv = skLv,
                        showUnmet = cbShowUnmetLevel.isChecked,
                        slotLabel = "${rule.artKey} $slotTitle",
                        currentValue = savedList.getOrNull(idx) ?: "",
                        slotAcquireLv = unlockLv,
                        alreadyPickedNames = otherArts
                    ) { picked ->
                        val list = artSlotValues.getOrPut(rule.artKey) { mutableListOf() }
                        while (list.size <= idx) list.add("")
                        list[idx] = picked
                        setDirty(true)
                        renderFeatAndArtSlotsSection()
                    }
                }

                val aCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        fillHex = if (hasArt) "#1E293B" else "#111827",
                        strokeHex = if (hasArt) "#059669" else "#334155",
                        radiusDp = 10,
                        strokeDp = 1
                    )
                    setPadding(dp(10), dp(7), dp(10), dp(7))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                    setOnClickListener { openArtPicker() }
                }
                val ar1 = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                ar1.addView(TextView(this).apply {
                    text = slotTitle
                    textSize = 10f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (unlockLv >= 5) "#FDE68A" else "#BAE6FD"))
                    background = makeModernCardBg(if (unlockLv >= 5) "#78350F" else "#0C4A6E", null, 6, 0)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    }
                })
                if (matchedMa != null) {
                    ar1.addView(TextView(this).apply {
                        text = "${matchedMa.artType}Lv.${matchedMa.level}"
                        textSize = 9.5f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#6EE7B7"))
                        background = makeModernCardBg("#064E3B", null, 999, 0)
                        setPadding(dp(6), dp(2), dp(6), dp(2))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(6)
                        }
                    })
                }
                ar1.addView(TextView(this).apply {
                    text = if (hasArt) {
                        if (curArt.startsWith("【")) curArt else "【$curArt】"
                    } else {
                        "＋ タップして${rule.artKey}を選択（Lv.${unlockLv}以下）"
                    }
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (hasArt) "#F8FAFC" else "#38BDF8"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                ar1.addView(TextView(this).apply {
                    text = if (hasArt) "変更 ▸" else "選択 ▸"
                    textSize = 10f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#CBD5E1"))
                    background = makeModernCardBg("#0F172A", "#475569", 999, 1)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                })
                aCard.addView(ar1)

                val artSum = matchedMa?.summary?.trim().orEmpty()
                if (hasArt && artSum.isNotBlank()) {
                    aCard.addView(TextView(this).apply {
                        text = artSum
                        textSize = 10.8f
                        maxLines = 2
                        setTextColor(Color.parseColor("#CBD5E1"))
                        setPadding(dp(2), dp(3), dp(2), 0)
                    })
                }
                containerArtSlots.addView(aCard)
            }
        }

        if (!anyArtRendered) {
            containerArtSlots.addView(TextView(this).apply {
                text = "エンハンサー・バード・ライダー・アルケミスト・ウォーリーダー・ジオマンサーを習得すると枠が出現します"
                textSize = 10.5f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            })
        }
    }

    private fun renderRaceLanguagesSection() {
        containerRaceLanguages.removeAllViews()
        if (cbDisableAutoLang.isChecked) {
            containerRaceLanguages.visibility = View.GONE
            return
        }
        containerRaceLanguages.visibility = View.VISIBLE
        val variant = currentMatchedVariant()
        val race = currentMatchedMasterRace()
        val initLangs = variant?.initialLanguages?.takeIf { it.isNotEmpty() }
            ?: race?.let { Sw25Calc.parseRaceInitialLanguages(it.languagesJson) }
            ?: emptyList()
        if (initLangs.isEmpty()) return

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        initLangs.forEach { lang ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(8), dp(5), dp(8), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            }
            row.addView(TextView(this).apply {
                text = "[初期] ${lang.name}"
                textSize = 12f
                setTextColor(colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = "会話:${if (lang.speak) "●" else "－"}  読文:${if (lang.read) "●" else "－"}"
                textSize = 11.5f
                setTextColor(colorGreen)
            })
            containerRaceLanguages.addView(row)
        }
    }

    private fun renderCustomLanguagesSection() {
        containerCustomLanguages.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        customLanguages.forEachIndexed { idx, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val ac = AutoCompleteTextView(this).apply {
                setText(item.name, false)
                hint = "言語名（例: 汎用蛮族語）"
                textSize = 12f
                setSingleLine(true)
                setTextColor(colorPrimary)
                setHintTextColor(colorSecondary)
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(dp(8), dp(2), dp(8), dp(2))
                threshold = 1
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(4) }
                setAdapter(ArrayAdapter(this@CharacterActivity, android.R.layout.simple_dropdown_item_1line, Sw25Calc.STANDARD_LANGUAGES))
                setOnClickListener { showDropDown() }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        item.name = s?.toString()?.trim() ?: ""
                        if (!isBindingUi) setDirty(true)
                    }
                })
            }

            val cbSpeak = CheckBox(this).apply {
                text = "話"
                textSize = 11f
                setTextColor(colorPrimary)
                isChecked = item.speak
                setOnCheckedChangeListener { _, checked ->
                    item.speak = checked
                    if (!isBindingUi) setDirty(true)
                }
            }

            val cbRead = CheckBox(this).apply {
                text = "読"
                textSize = 11f
                setTextColor(colorPrimary)
                isChecked = item.read
                setOnCheckedChangeListener { _, checked ->
                    item.read = checked
                    if (!isBindingUi) setDirty(true)
                }
            }

            val btnDel = TextView(this).apply {
                text = "✕"
                textSize = 13f
                setTextColor(colorRed)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_input_box)
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(32)).apply { marginStart = dp(2) }
                setOnClickListener {
                    customLanguages.removeAt(idx)
                    setDirty(true)
                    renderCustomLanguagesSection()
                }
            }

            row.addView(ac)
            row.addView(cbSpeak)
            row.addView(cbRead)
            row.addView(btnDel)
            containerCustomLanguages.addView(row)
        }
    }

    // =========================================================================
    // Tab 3: 購入済み所持品限定・複数武器カード・部位別防具・合算行・部位別装飾品
    // =========================================================================
    private fun weaponsForCategory(category: String): List<MasterWeapon> {
        val cat = category.trim()
        return allMasterWeapons
            .filter { it.displayCategory == cat }
            .sortedWith(Sw25EquipSort.weaponComparator)
    }

    private fun armorsForCategory(category: String): List<MasterArmor> {
        val cat = category.trim()
        return allMasterArmors
            .filter { it.displayCategory == cat }
            .sortedWith(Sw25EquipSort.armorComparator)
    }

    private fun inferArmorRoleAndCategory(index: Int, rawCategory: String, rawName: String): Pair<String, String> {
        val cat = rawCategory.trim()
        val matchedMaster = if (rawName.isNotBlank()) allMasterArmors.firstOrNull { it.name == rawName } else null
        val effCat = when {
            cat in Sw25EquipSort.BODY_ARMOR_CATEGORIES || cat == "盾" || cat == "その他" -> cat
            matchedMaster != null -> matchedMaster.displayCategory
            cat.contains("盾") -> "盾"
            cat.contains("金属") && !cat.contains("非") -> "金属鎧"
            cat.contains("鎧") || cat.contains("非金属") -> "非金属鎧"
            cat.isNotBlank() -> "その他"
            index == 0 -> "非金属鎧"
            else -> "盾"
        }
        val role = when (effCat) {
            "盾" -> "盾"
            "その他" -> "他"
            else -> "鎧"
        }
        val normalizedCat = when (role) {
            "鎧" -> if (effCat in Sw25EquipSort.BODY_ARMOR_CATEGORIES) effCat else "非金属鎧"
            "盾" -> "盾"
            else -> "その他"
        }
        return role to normalizedCat
    }

    private fun armorSlotLabel(targetIndex: Int): String {
        val role = armorItems.getOrNull(targetIndex)?.slotRole ?: "鎧"
        var count = 0
        for (i in 0..targetIndex) {
            if (armorItems.getOrNull(i)?.slotRole == role) count++
        }
        return "$role$count"
    }

    private fun sanitizeArmorComboExclusivity(combo: MutableArmorCombo) {
        var hasBody = false
        var hasShield = false
        val cleaned = mutableListOf<Int>()
        for (idx in combo.checkedIndices.sorted()) {
            val item = armorItems.getOrNull(idx) ?: continue
            when (item.slotRole) {
                "鎧" -> {
                    if (!hasBody) {
                        hasBody = true
                        cleaned.add(idx)
                    }
                }
                "盾" -> {
                    if (!hasShield) {
                        hasShield = true
                        cleaned.add(idx)
                    }
                }
                else -> cleaned.add(idx)
            }
        }
        combo.checkedIndices.clear()
        combo.checkedIndices.addAll(cleaned)
    }

    private fun makeLabeledCol(label: String, weight: Float, child: View): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                marginEnd = dp(3)
            }
            addView(TextView(this@CharacterActivity).apply {
                text = label
                textSize = 9.5f
                setTextColor(ContextCompat.getColor(this@CharacterActivity, R.color.text_secondary))
            })
            child.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32))
            addView(child)
        }

    private fun renderWeaponsSection() {
        containerWeapons.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        val myPendingOrders = RaxiaWorldRepository.loadPendingCraftOrders(this).filter { it.characterId == currentId }
        if (myPendingOrders.isNotEmpty()) {
            val calNow = RaxiaWorldRepository.loadCalendar(this)
            val pendBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    RaxiaWorldRepository.showPendingCraftOrdersDialog(this@CharacterActivity) {
                        characters = CharacterRepository.loadAll(this@CharacterActivity)
                        characters.firstOrNull { it.id == currentId }?.let { applySheetToUi(it, markDirty = false) }
                    }
                }
            }
            val lines = myPendingOrders.joinToString("\n") { o ->
                val rem = o.remainingDays(calNow)
                val st = if (o.isReady(calNow)) "✅『${o.regionName}』で完成保管中（現地再訪で自動受領）" else "あと${rem}日（${o.readyDateLabel}）"
                "🔨 預かり中:「${o.originalItemName} → ${o.completedItemName}」＠${o.regionName}｜$st"
            }
            pendBox.addView(TextView(this).apply {
                text = "$lines\n（タップで預かり詳細・現地での滞在進行を確認）"
                textSize = 11f
                setTextColor(colorAmber)
                setTypeface(null, Typeface.BOLD)
            })
            containerWeapons.addView(pendBox)
        }

        if (weaponItems.isEmpty()) {
            val defaultPunchSkill = listOf("lvGra", "lvBat", "lvFig", "lvFen")
                .filter { (skillLevels[it] ?: 0) > 0 }
                .maxByOrNull { skillLevels[it] ?: 0 } ?: "lvFig"
            weaponItems.add(
                MutableWeapon(
                    name = "パンチ",
                    usage = "1H拳",
                    reqStr = 0,
                    hitMod = 0,
                    k = 0,
                    critical = 12,
                    extraDb = 0,
                    category = "格闘",
                    skillKey = defaultPunchSkill
                )
            )
        }

        weaponItems.forEachIndexed { idx, wItem ->
            if (wItem.category.isBlank()) {
                wItem.category = allMasterWeapons.firstOrNull { it.name == wItem.name }?.displayCategory ?: "ソード"
            }

            val hasW = wItem.name.isNotBlank()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg(
                    fillHex = if (hasW) "#162032" else "#111827",
                    strokeHex = if (wItem.isDedicated) "#D97706" else if (hasW) "#334155" else "#38BDF8",
                    radiusDp = 12,
                    strokeDp = 1
                )
                setPadding(dp(10), dp(9), dp(10), dp(9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(7) }
            }

            fun openOwnedWeaponDialog() {
                val snap = buildSheetFromUi()
                CharacterPickers.showCategoryWeaponPicker(
                    context = this@CharacterActivity,
                    sheet = snap,
                    currentWeaponCardIndex = idx,
                    category = wItem.category,
                    candidatesInCategory = weaponsForCategory(wItem.category),
                    currentName = wItem.name,
                    preferredSkillKey = wItem.skillKey,
                    onOpenShop = { openShopForCurrentCharacter("weapon") },
                    allMasterWeaponsPool = allMasterWeapons
                ) { picked ->
                    if (picked == null) {
                        wItem.name = ""
                        wItem.usage = "-"
                        wItem.reqStr = 0
                        wItem.hitMod = 0
                        wItem.k = 0
                        wItem.critical = 12
                        wItem.extraDb = 0
                    } else {
                        val ev = Sw25EquipRules.evaluateWeaponEligibility(
                            sheet = snap,
                            mw = picked,
                            weaponSlotIndex = idx,
                            preferredSkillKey = wItem.skillKey
                        )
                        wItem.name = picked.name
                        wItem.usage = picked.usage
                        wItem.reqStr = picked.reqStr
                        wItem.hitMod = picked.hit
                        wItem.k = picked.k
                        wItem.critical = picked.c
                        wItem.extraDb = picked.db
                        wItem.category = picked.displayCategory
                        wItem.skillKey = ev.recommendedSkillKey
                        if (wItem.note.isBlank() && picked.description.contains("防護点+1")) {
                            wItem.note = "@防護点+1"
                        }
                    }
                    setDirty(true)
                    renderWeaponsSection()
                    recalculateAll()
                }
            }

            val weaponHeaderBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg("#0F172A", "#1E293B", 10, 1)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                setOnClickListener { openOwnedWeaponDialog() }
            }

            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = "⚔ #${idx + 1}"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#BAE6FD"))
                background = makeModernCardBg("#0369A1", null, 7, 0)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(7)
                }
            })
            titleRow.addView(TextView(this).apply {
                text = if (hasW) wItem.name else "＋ タップして所持武器から選択"
                textSize = 14f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasW) "#F8FAFC" else "#38BDF8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            titleRow.addView(TextView(this).apply {
                text = if (hasW) "武器変更 ▸" else "選択 ▸"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                background = makeModernCardBg("#1E293B", "#38BDF8", 999, 1)
                setPadding(dp(9), dp(3), dp(9), dp(3))
            })
            if (weaponItems.size > 1) {
                titleRow.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorRed)
                    background = makeModernCardBg("#1E293B", "#7F1D1D", 8, 1)
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginStart = dp(6) }
                    setOnClickListener {
                        weaponItems.removeAt(idx)
                        setDirty(true)
                        renderWeaponsSection()
                        recalculateAll()
                    }
                })
            }
            weaponHeaderBox.addView(titleRow)

            if (hasW) {
                val hitModS = if (wItem.hitMod >= 0) "+${wItem.hitMod}" else "${wItem.hitMod}"
                val dbModS = if (wItem.extraDb >= 0) "+${wItem.extraDb}" else "${wItem.extraDb}"
                weaponHeaderBox.addView(TextView(this).apply {
                    text = "カテゴリ:${wItem.category}  ｜  用法:${wItem.usage}  ｜  必筋:${wItem.reqStr}  ｜  武器修正(命中$hitModS / 追加D$dbModS)"
                    textSize = 10.2f
                    isSingleLine = true
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, dp(4), 0, 0)
                })
            }
            card.addView(weaponHeaderBox)

            val statBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(7) }
            }

            fun makeWeaponStatTile(
                caption: String,
                initialVal: String,
                weight: Float,
                valHex: String,
                isInteractive: Boolean = false,
                marginEndDp: Int = 5
            ): Pair<LinearLayout, TextView> {
                lateinit var valTv: TextView
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        fillHex = if (isInteractive) "#1E293B" else "#0F172A",
                        strokeHex = if (isInteractive) "#38BDF8" else "#1E293B",
                        radiusDp = 9,
                        strokeDp = 1
                    )
                    setPadding(dp(7), dp(5), dp(7), dp(5))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                        marginEnd = dp(marginEndDp)
                    }
                    addView(TextView(this@CharacterActivity).apply {
                        text = caption
                        textSize = 9.5f
                        isSingleLine = true
                        setTextColor(Color.parseColor(if (isInteractive) "#7DD3FC" else "#94A3B8"))
                    })
                    valTv = TextView(this@CharacterActivity).apply {
                        text = initialVal
                        textSize = if (isInteractive) 11.2f else 13f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(valHex))
                        setPadding(0, dp(1), 0, 0)
                    }
                    addView(valTv)
                }
                return tile to valTv
            }

            val curSkName = weaponSkillOptions.firstOrNull { it.first == wItem.skillKey }?.second ?: "ファイター"
            val (skillTile, tvSkVal) = makeWeaponStatTile("使用技能 ▾", curSkName, 1.48f, "#E0F2FE", isInteractive = true)
            skillTile.setOnClickListener {
                val snap = buildSheetFromUi()
                val mw = allMasterWeapons.firstOrNull { it.name == wItem.name && it.usage == wItem.usage }
                    ?: allMasterWeapons.firstOrNull { it.name == wItem.name }
                val labels = weaponSkillOptions.map { (k, nm) ->
                    val lv = snap.skillLevel(k)
                    val mark = if (k == wItem.skillKey) "★ " else ""
                    val err = if (wItem.name.isNotBlank()) {
                        Sw25EquipRules.checkSkillCanUseWeapon(snap, k, wItem.category, wItem.usage, wItem.name, mw?.description ?: "", wItem.reqStr, wItem.note)
                    } else null
                    val suffix = if (err != null) "  [不可: $err]" else ""
                    "$mark$nm (Lv.$lv)$suffix"
                }
                StyledChoiceDialog.show(
                    context = this@CharacterActivity,
                    title = "⚔ 武器 #${idx + 1} の使用技能を選択",
                    options = labels
                ) { pos ->
                    val newKey = weaponSkillOptions.getOrNull(pos)?.first ?: return@show
                    if (wItem.name.isNotBlank()) {
                        val err = Sw25EquipRules.checkSkillCanUseWeapon(
                            sheet = snap,
                            skillKey = newKey,
                            categoryJa = wItem.category,
                            usage = wItem.usage,
                            name = wItem.name,
                            description = mw?.description ?: "",
                            reqStr = wItem.reqStr,
                            rowNote = wItem.note
                        )
                        if (err != null) {
                            Toast.makeText(this@CharacterActivity, "その技能では扱えません: $err", Toast.LENGTH_LONG).show()
                            return@show
                        }
                    }
                    wItem.skillKey = newKey
                    setDirty(true)
                    renderWeaponsSection()
                    recalculateAll()
                }
            }
            val (hitTile, tvHitVal) = makeWeaponStatTile("命中力", "0", 0.78f, "#F8FAFC")
            val (pwrTile, tvPwrVal) = makeWeaponStatTile("威力 / C値", "k${wItem.k} @${wItem.critical}", 1.1f, "#FCD34D")
            val (dbTile, tvDbVal) = makeWeaponStatTile("追加D", "+0", 0.78f, "#34D399", marginEndDp = 0)

            wItem.tvSkillValue = tvSkVal
            wItem.tvHitValue = tvHitVal
            wItem.tvPowerValue = tvPwrVal
            wItem.tvDbValue = tvDbVal

            statBar.addView(skillTile)
            statBar.addView(hitTile)
            statBar.addView(pwrTile)
            statBar.addView(dbTile)
            card.addView(statBar)

            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(7) }
            }

            actionRow.addView(TextView(this).apply {
                text = if (wItem.isDedicated) "✦ 専用(器+2) ON" else "✦ 専用(器+2)"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (wItem.isDedicated) "#FDE68A" else "#94A3B8"))
                background = makeModernCardBg(
                    if (wItem.isDedicated) "#78350F" else "#1E293B",
                    if (wItem.isDedicated) "#F59E0B" else "#334155",
                    999,
                    1
                )
                setPadding(dp(9), dp(5), dp(9), dp(5))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener {
                    wItem.isDedicated = !wItem.isDedicated
                    setDirty(true)
                    renderWeaponsSection()
                    recalculateAll()
                }
            })

            val siblingModes = if (wItem.name.isNotBlank()) {
                allMasterWeapons.filter { it.name == wItem.name && it.displayCategory == wItem.category }
            } else emptyList()
            if (siblingModes.size >= 2) {
                actionRow.addView(TextView(this).apply {
                    text = "🔄 用法(${wItem.usage})"
                    textSize = 10.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FDE68A"))
                    background = makeModernCardBg("#1E293B", "#D97706", 999, 1)
                    setPadding(dp(9), dp(5), dp(9), dp(5))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(5)
                    }
                    setOnClickListener {
                        val snap = buildSheetFromUi()
                        val curIdx = siblingModes.indexOfFirst { it.usage == wItem.usage }.coerceAtLeast(0)
                        var pickedMode: MasterWeapon? = null
                        var pickedEval: Sw25EquipRules.WeaponCheckResult? = null
                        var firstRejectReason: String? = null
                        for (step in 1 until siblingModes.size) {
                            val cand = siblingModes[(curIdx + step) % siblingModes.size]
                            val ev = Sw25EquipRules.evaluateWeaponEligibility(snap, cand, idx, wItem.skillKey)
                            if (ev.canEquip) {
                                pickedMode = cand
                                pickedEval = ev
                                break
                            } else if (firstRejectReason == null) {
                                firstRejectReason = "用法[${cand.usage}]: ${ev.reason}"
                            }
                        }
                        if (pickedMode == null || pickedEval == null) {
                            Toast.makeText(this@CharacterActivity, "別用法へ切り替えられません（${firstRejectReason ?: "条件未達"}）", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        wItem.usage = pickedMode.usage
                        wItem.reqStr = pickedMode.reqStr
                        wItem.hitMod = pickedMode.hit
                        wItem.k = pickedMode.k
                        wItem.critical = pickedMode.c
                        wItem.extraDb = pickedMode.db
                        wItem.skillKey = pickedEval.recommendedSkillKey
                        setDirty(true)
                        renderWeaponsSection()
                        recalculateAll()
                    }
                })
            }

            val hasNote = wItem.note.isNotBlank()
            actionRow.addView(TextView(this).apply {
                text = if (hasNote) "📝 ${wItem.note}" else "📝 備考・補正"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasNote) "#6EE7B7" else "#CBD5E1"))
                background = makeModernCardBg(
                    if (hasNote) "#064E3B" else "#1E293B",
                    if (hasNote) "#10B981" else "#334155",
                    999,
                    1
                )
                setPadding(dp(9), dp(5), dp(9), dp(5))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener {
                    showModernNoteEditorDialog(
                        title = "📝 武器 #${idx + 1} の備考・補正タグ",
                        initialValue = wItem.note,
                        hintText = "例: @防護点+1 / #器用度+2 / #筋力15",
                        quickPresets = listOf("@防護点+1", "#命中+1", "#追加D+1", "#器用度+2", "#C値-1", "[巨人化]")
                    ) { updatedNote ->
                        wItem.note = updatedNote
                        setDirty(true)
                        renderWeaponsSection()
                        recalculateAll()
                    }
                }
            })

            actionRow.addView(TextView(this).apply {
                text = "🧮 電卓へ"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#A7F3D0"))
                background = makeModernCardBg("#065F46", "#34D399", 999, 1)
                setPadding(dp(9), dp(5), dp(9), dp(5))
                setOnClickListener {
                    if (wItem.name.isBlank()) {
                        Toast.makeText(this@CharacterActivity, "先に所持武器を選択してください", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val sheet = buildSheetFromUi()
                    CharacterPickers.showPresetTransferDialog(this@CharacterActivity, sheet, wItem.toEntry(), weaponIndex = idx)
                }
            })
            card.addView(actionRow)

            val tvSummary = TextView(this).apply {
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorRed)
                setPadding(dp(4), dp(5), dp(4), 0)
                visibility = View.GONE
            }
            wItem.tvLiveSummary = tvSummary
            card.addView(tvSummary)

            containerWeapons.addView(card)
        }
    }

    private fun renderArmorsSection() {
        containerArmors.removeAllViews()
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (armorItems.isEmpty()) {
            armorItems.add(MutableArmor(slotRole = "鎧", name = "", category = "非金属鎧"))
            armorItems.add(MutableArmor(slotRole = "盾", name = "", category = "盾"))
        }

        armorItems.forEachIndexed { idx, aItem ->
            aItem.category = aItem.normalizedCategory()
            val slotLbl = armorSlotLabel(idx)
            val isShield = aItem.slotRole == "盾"
            val hasA = aItem.name.isNotBlank() || aItem.defPoint != 0 || aItem.evaMod != 0

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg(
                    fillHex = if (hasA) "#162032" else "#111827",
                    strokeHex = if (aItem.isDedicated) "#D97706" else if (hasA) "#334155" else "#475569",
                    radiusDp = 11,
                    strokeDp = 1
                )
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }

            fun openOwnedArmorDialog() {
                if (aItem.slotRole != "鎧" && aItem.slotRole != "盾") return
                val snap = buildSheetFromUi()
                val shopKind = if (isShield) "shield" else "armor"
                CharacterPickers.showCategoryArmorPicker(
                    context = this@CharacterActivity,
                    sheet = snap,
                    currentArmorIndex = idx,
                    category = aItem.category,
                    candidatesInCategory = armorsForCategory(aItem.category),
                    currentName = aItem.name,
                    onOpenShop = { openShopForCurrentCharacter(shopKind) },
                    allMasterArmorsPool = allMasterArmors
                ) { picked ->
                    if (picked == null) {
                        aItem.name = ""
                        aItem.reqStr = 0
                        aItem.evaMod = 0
                        aItem.defPoint = 0
                    } else {
                        aItem.name = picked.name
                        aItem.category = picked.displayCategory
                        aItem.reqStr = picked.reqStr
                        aItem.evaMod = picked.eva
                        aItem.defPoint = picked.def
                    }
                    setDirty(true)
                    renderArmorsSection()
                    renderArmorCombosSection()
                    recalculateAll()
                }
            }

            val topBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg("#0F172A", "#1E293B", 9, 1)
                setPadding(dp(9), dp(7), dp(9), dp(7))
                setOnClickListener { openOwnedArmorDialog() }
            }

            val r1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            r1.addView(TextView(this).apply {
                text = if (isShield) "🔰 $slotLbl" else "🛡 $slotLbl"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isShield) "#FDE68A" else "#BAE6FD"))
                background = makeModernCardBg(if (isShield) "#78350F" else "#0369A1", null, 7, 0)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(7)
                }
            })
            r1.addView(TextView(this).apply {
                text = when {
                    hasA -> aItem.name.ifBlank { aItem.category }
                    isShield -> "＋ タップして所持している盾を選択"
                    else -> "＋ タップして所持している鎧を選択"
                }
                textSize = 13.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasA) "#F8FAFC" else "#38BDF8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (aItem.slotRole == "鎧" || aItem.slotRole == "盾") {
                r1.addView(TextView(this).apply {
                    text = if (hasA) "変更 ▸" else "選択 ▸"
                    textSize = 10.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7DD3FC"))
                    background = makeModernCardBg("#1E293B", "#38BDF8", 999, 1)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                })
            }
            if (armorItems.size > 2) {
                r1.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorRed)
                    background = makeModernCardBg("#1E293B", "#7F1D1D", 8, 1)
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginStart = dp(6) }
                    setOnClickListener {
                        armorItems.removeAt(idx)
                        armorComboItems.forEach { combo ->
                            val updated = combo.checkedIndices.mapNotNull { old ->
                                when {
                                    old == idx -> null
                                    old > idx -> old - 1
                                    else -> old
                                }
                            }
                            combo.checkedIndices.clear()
                            combo.checkedIndices.addAll(updated)
                            sanitizeArmorComboExclusivity(combo)
                        }
                        setDirty(true)
                        renderArmorsSection()
                        renderArmorCombosSection()
                        recalculateAll()
                    }
                })
            }
            topBox.addView(r1)

            if (hasA) {
                val evaS = if (aItem.evaMod >= 0) "+${aItem.evaMod}" else "${aItem.evaMod}"
                topBox.addView(TextView(this).apply {
                    text = "種別:${aItem.category}  ｜  必筋:${aItem.reqStr}  ｜  防護点:+${aItem.defPoint}  ｜  回避修正:$evaS"
                    textSize = 10.8f
                    isSingleLine = true
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(4), 0, 0)
                })
            }
            card.addView(topBox)

            val subRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
            }
            subRow.addView(TextView(this).apply {
                text = if (aItem.isDedicated) "✦ 専用(敏+2) ON" else "✦ 専用(敏+2)"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (aItem.isDedicated) "#FDE68A" else "#94A3B8"))
                background = makeModernCardBg(
                    if (aItem.isDedicated) "#78350F" else "#1E293B",
                    if (aItem.isDedicated) "#F59E0B" else "#334155",
                    999,
                    1
                )
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    aItem.isDedicated = !aItem.isDedicated
                    setDirty(true)
                    renderArmorsSection()
                    recalculateAll()
                }
            })

            val hasArmorNote = aItem.note.isNotBlank()
            subRow.addView(TextView(this).apply {
                text = if (hasArmorNote) "📝 ${aItem.note}" else "📝 防具備考（@補正など）"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (hasArmorNote) "#6EE7B7" else "#94A3B8"))
                background = makeModernCardBg(
                    if (hasArmorNote) "#064E3B" else "#1E293B",
                    if (hasArmorNote) "#10B981" else "#334155",
                    999,
                    1
                )
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    showModernNoteEditorDialog(
                        title = "📝 $slotLbl の備考・常時補正",
                        initialValue = aItem.note,
                        hintText = "例: @精神抵抗力+2 / @防護点+1",
                        quickPresets = listOf("@防護点+1", "@回避力+1", "@生命抵抗力+1", "@精神抵抗力+2")
                    ) { updated ->
                        aItem.note = updated
                        setDirty(true)
                        renderArmorsSection()
                        recalculateAll()
                    }
                }
            })
            card.addView(subRow)

            containerArmors.addView(card)
        }
    }

    private fun renderArmorCombosSection() {
        containerArmorCombos.removeAllViews()
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (armorComboItems.isEmpty()) {
            val defaultCombo = MutableArmorCombo(checkedIndices = armorItems.indices.toMutableSet())
            sanitizeArmorComboExclusivity(defaultCombo)
            armorComboItems.add(defaultCombo)
        } else {
            armorComboItems.forEach { sanitizeArmorComboExclusivity(it) }
        }

        armorComboItems.forEachIndexed { cIdx, combo ->
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg("#162032", "#334155", 11, 1)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val curEvaSkLabel = evasionSkillOptions.firstOrNull { it.first == combo.skillKey }?.second ?: "自動(最高Lv)"
            topRow.addView(TextView(this).apply {
                text = "回避技能: $curEvaSkLabel ▾"
                textSize = 11f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E0F2FE"))
                background = makeModernCardBg("#1E293B", "#38BDF8", 999, 1)
                setPadding(dp(9), dp(5), dp(9), dp(5))
                setOnClickListener {
                    StyledChoiceDialog.show(
                        context = this@CharacterActivity,
                        title = "⚡ 回避力判定に用いる技能を選択",
                        options = evasionSkillOptions.map { (k, lbl) ->
                            val mark = if (k == combo.skillKey) "★ " else ""
                            "$mark$lbl"
                        }
                    ) { p ->
                        combo.skillKey = evasionSkillOptions[p].first
                        setDirty(true)
                        renderArmorCombosSection()
                        recalculateAll()
                    }
                }
            })

            val tvResult = TextView(this).apply {
                text = "回避力: 0  ｜  防護点: 0"
                textSize = 13f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorGreen)
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            combo.tvResult = tvResult
            topRow.addView(tvResult)

            if (armorComboItems.size > 1) {
                topRow.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 11.5f
                    setTextColor(colorRed)
                    gravity = Gravity.CENTER
                    background = makeModernCardBg("#1E293B", "#7F1D1D", 8, 1)
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginStart = dp(4) }
                    setOnClickListener {
                        armorComboItems.removeAt(cIdx)
                        setDirty(true)
                        renderArmorCombosSection()
                        recalculateAll()
                    }
                })
            }
            box.addView(topRow)

            armorItems.indices.chunked(3).forEach { indexChunk ->
                val checksRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }
                indexChunk.forEach { aIdx ->
                    val ar = armorItems[aIdx]
                    val slotLbl = armorSlotLabel(aIdx)
                    val checked = aIdx in combo.checkedIndices
                    val shortLabel = (if (checked) "✓ " else "") + slotLbl + ":" +
                        (if (ar.name.isNotBlank()) ar.name.take(7) else "未装備")
                    checksRow.addView(TextView(this).apply {
                        text = shortLabel
                        textSize = 10.5f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(if (checked) "#A7F3D0" else "#94A3B8"))
                        background = makeModernCardBg(
                            if (checked) "#064E3B" else "#1E293B",
                            if (checked) "#10B981" else "#334155",
                            999,
                            1
                        )
                        setPadding(dp(9), dp(4), dp(9), dp(4))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(5)
                        }
                        setOnClickListener {
                            val nextChecked = aIdx !in combo.checkedIndices
                            if (nextChecked) {
                                if (ar.slotRole == "鎧" || ar.slotRole == "盾") {
                                    combo.checkedIndices.removeAll { otherIdx ->
                                        otherIdx != aIdx && armorItems.getOrNull(otherIdx)?.slotRole == ar.slotRole
                                    }
                                }
                                combo.checkedIndices.add(aIdx)
                            } else {
                                combo.checkedIndices.remove(aIdx)
                            }
                            setDirty(true)
                            renderArmorCombosSection()
                            recalculateAll()
                        }
                    })
                }
                box.addView(checksRow)
            }

            val hasComboNote = combo.note.isNotBlank()
            box.addView(TextView(this).apply {
                text = if (hasComboNote) "📝 パターン補正: ${combo.note}" else "📝 パターン補正タグ（#敏捷度+2 / [巨人化] 等）"
                textSize = 10.2f
                isSingleLine = true
                setTextColor(Color.parseColor(if (hasComboNote) "#6EE7B7" else "#94A3B8"))
                setPadding(dp(2), dp(6), dp(2), 0)
                setOnClickListener {
                    showModernNoteEditorDialog(
                        title = "📝 防具合計パターンの補正タグ",
                        initialValue = combo.note,
                        hintText = "例: #敏捷度+2 / #回避+1 / #防護+1",
                        quickPresets = listOf("#回避+1", "#防護+1", "#敏捷度+2", "[巨人化]")
                    ) { updated ->
                        combo.note = updated
                        setDirty(true)
                        renderArmorCombosSection()
                        recalculateAll()
                    }
                }
            })

            containerArmorCombos.addView(box)
        }
    }

    private fun accessoriesForSlot(slot: String): List<MasterAccessory> {
        return allMasterAccessories
            .filter { Sw25EquipRules.doesAccessoryFitSlot(it.slotPart, slot, allowAnyInOther = false) }
            .sortedWith(Sw25EquipSort.accessoryComparator)
    }

    private fun ensureBaseAccessoriesOrder() {
        val ordered = mutableListOf<MutableAccessory>()
        CharacterSheet.ACCESSORY_SLOTS.forEach { slot ->
            val matches = accessoryItems.filter { it.slot == slot }
            val primary = matches.firstOrNull { !it.isSubSlot } ?: MutableAccessory(slot = slot, isSubSlot = false)
            ordered.add(primary)
            matches.filter { it !== primary }.forEach { sub ->
                ordered.add(
                    MutableAccessory(
                        slot = slot,
                        name = sub.name,
                        note = sub.note,
                        isSubSlot = true,
                        dedicatedType = sub.dedicatedType
                    )
                )
            }
        }
        accessoryItems.clear()
        accessoryItems.addAll(ordered)
    }

    private fun renderAccessoriesSection() {
        ensureBaseAccessoriesOrder()
        containerAccessories.removeAllViews()

        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        accessoryItems.forEachIndexed { idx, acc ->
            val hasSubBelow = !acc.isSubSlot && accessoryItems.any { it.slot == acc.slot && it.isSubSlot }
            val hasAcc = acc.name.isNotBlank()

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg(
                    fillHex = if (hasAcc) "#162032" else "#111827",
                    strokeHex = if (acc.dedicatedType.isNotBlank()) "#D97706" else if (hasAcc) "#334155" else "#1E293B",
                    radiusDp = 10,
                    strokeDp = 1
                )
                setPadding(dp(9), dp(7), dp(9), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(if (acc.isSubSlot) 3 else 5)
                    if (acc.isSubSlot) marginStart = dp(12)
                }
            }

            val candidates = accessoriesForSlot(acc.slot)

            fun openOwnedAccessoryDialog() {
                val snap = buildSheetFromUi()
                CharacterPickers.showSlotAccessoryPicker(
                    context = this@CharacterActivity,
                    sheet = snap,
                    currentAccessoryIndex = idx,
                    slot = acc.slot,
                    strictSlotCandidates = candidates,
                    allAccessories = allMasterAccessories,
                    currentName = acc.name,
                    onOpenShop = { openShopForCurrentCharacter("accessory") }
                ) { picked ->
                    if (picked == null) {
                        acc.name = ""
                        acc.note = ""
                    } else {
                        acc.name = picked.name
                        val autoAt = picked.atModifier.ifBlank { suggestAtTagForAccessory(picked.name) }
                        val descShort = picked.description.take(45)
                        acc.note = listOf(autoAt, descShort).filter { it.isNotBlank() }.joinToString(" ")
                    }
                    setDirty(true)
                    renderAccessoriesSection()
                    recalculateAll()
                }
            }

            val row1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            row1.addView(TextView(this).apply {
                text = if (acc.isSubSlot) "↳ ${acc.slot}+" else acc.slot
                textSize = 10.5f
                isSingleLine = true
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (acc.isSubSlot) "#BAE6FD" else "#E2E8F0"))
                background = makeModernCardBg(if (acc.isSubSlot) "#0C4A6E" else "#1E293B", "#334155", 7, 1)
                setPadding(dp(7), dp(3), dp(7), dp(3))
                layoutParams = LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(7)
                }
            })

            row1.addView(TextView(this).apply {
                text = if (hasAcc) acc.name else "＋ 所持［${acc.slot}］から選択"
                textSize = 12.5f
                isSingleLine = true
                setTypeface(null, if (hasAcc) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (hasAcc) "#F8FAFC" else "#64748B"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener { openOwnedAccessoryDialog() }
            })

            val (dedLabel, dedBg, dedFg) = when (acc.dedicatedType) {
                "HP" -> Triple("❤️専用HP+2", "#7F1D1D", "#FECACA")
                "MP" -> Triple("💧専用MP+2", "#1E3A8A", "#BFDBFE")
                else -> Triple("専用:なし", "#1E293B", "#94A3B8")
            }
            row1.addView(TextView(this).apply {
                text = dedLabel
                textSize = 9.8f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(dedFg))
                background = makeModernCardBg(dedBg, "#334155", 999, 1)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(4)
                }
                setOnClickListener {
                    acc.dedicatedType = when (acc.dedicatedType) {
                        "" -> "HP"
                        "HP" -> "MP"
                        else -> ""
                    }
                    setDirty(true)
                    renderAccessoriesSection()
                    recalculateAll()
                }
            })

            if (!acc.isSubSlot) {
                row1.addView(TextView(this).apply {
                    text = if (hasSubBelow) "サブON" else "＋サブ"
                    textSize = 9.8f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (hasSubBelow) "#7DD3FC" else "#94A3B8"))
                    background = makeModernCardBg(if (hasSubBelow) "#0C4A6E" else "#1E293B", "#334155", 999, 1)
                    setPadding(dp(7), dp(3), dp(7), dp(3))
                    setOnClickListener {
                        if (!hasSubBelow) {
                            accessoryItems.add(idx + 1, MutableAccessory(slot = acc.slot, isSubSlot = true))
                        } else {
                            accessoryItems.removeAll { it.slot == acc.slot && it.isSubSlot }
                        }
                        setDirty(true)
                        renderAccessoriesSection()
                        recalculateAll()
                    }
                })
            } else {
                row1.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 11f
                    setTextColor(colorRed)
                    gravity = Gravity.CENTER
                    background = makeModernCardBg("#1E293B", "#7F1D1D", 7, 1)
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                    setOnClickListener {
                        accessoryItems.removeAt(idx)
                        setDirty(true)
                        renderAccessoriesSection()
                        recalculateAll()
                    }
                })
            }
            card.addView(row1)

            if (hasAcc || acc.note.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = if (acc.note.isNotBlank()) "📝 ${acc.note}" else "📝 タップして効果・@補正タグを編集"
                    textSize = 10.5f
                    maxLines = 1
                    setTextColor(Color.parseColor(if (acc.note.contains("@")) "#6EE7B7" else "#94A3B8"))
                    setPadding(dp(2), dp(4), dp(2), 0)
                    setOnClickListener {
                        showModernNoteEditorDialog(
                            title = "📝 ［${acc.slot}］${acc.name} の効果・@補正",
                            initialValue = acc.note,
                            hintText = "例: @器用度増強+1 / @防護点+1",
                            quickPresets = listOf("@器用度増強+1", "@敏捷度増強+1", "@筋力増強+1", "@知力増強+1", "@防護点+1", "@移動力+2")
                        ) { updated ->
                            acc.note = updated
                            setDirty(true)
                            renderAccessoriesSection()
                            recalculateAll()
                        }
                    }
                })
            }
            containerAccessories.addView(card)
        }
    }

    private fun suggestAtTagForAccessory(name: String): String = when {
        name.contains("巧みの指輪") -> "@器用度増強+1"
        name.contains("俊足の指輪") || name.contains("疾風の指輪") -> "@敏捷度増強+1"
        name.contains("剛力の指輪") || name.contains("怪力の指輪") -> "@筋力増強+1"
        name.contains("知性の指輪") || name.contains("叡智の指輪") -> "@知力増強+1"
        name.contains("宗匠の腕輪") -> "@器用度増強+2"
        name.contains("疾風の腕輪") -> "@敏捷度増強+2"
        name.contains("怪力の腕輪") -> "@筋力増強+2"
        name.contains("叡智の腕輪") -> "@知力増強+2"
        name.contains("叡智のとんがり帽子") -> "@魔物知識+2"
        name.contains("とんがり帽子") -> "@魔物知識+1"
        name.contains("ブラックベルト") || name.contains("アイソアーマスク") -> "@防護点+1"
        name.contains("韋駄天ブーツ") -> "@移動力+5"
        name.contains("正しき信念のリング") -> "@精神抵抗力+2"
        name.contains("信念のリング") -> "@精神抵抗力+1"
        else -> ""
    }

    private fun renderOwnedInventorySection() {
        containerOwnedInventory.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)

        val valid = ownedInventoryList.filter { it.quantity > 0 }
        if (valid.isEmpty()) {
            containerOwnedInventory.addView(TextView(this).apply {
                text = "購入済みアイテムはありません（「ショップへ」から装備や消耗品を購入できます）"
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            })
            return
        }

        val equippedNames = (
            weaponItems.mapNotNull { it.name.takeIf { n -> n.isNotBlank() } } +
                armorItems.mapNotNull { it.name.takeIf { n -> n.isNotBlank() } } +
                accessoryItems.mapNotNull { it.name.takeIf { n -> n.isNotBlank() } }
            ).toSet()

        valid.forEachIndexed { idx, entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(8), dp(5), dp(8), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }

            val isEq = entry.name in equippedNames
            row.addView(TextView(this).apply {
                val eqBadge = if (isEq) " [装備中]" else ""
                text = "${entry.name} ×${entry.quantity}$eqBadge"
                textSize = 12f
                if (isEq) setTypeface(null, Typeface.BOLD)
                setTextColor(if (isEq) colorGreen else colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            row.addView(TextView(this).apply {
                text = "${fmtNum(entry.unitPrice)}G"
                textSize = 10.5f
                setTextColor(colorSecondary)
                setPadding(dp(4), 0, dp(6), 0)
            })

            if (entry.kind in setOf("potion", "ammo", "gear", "skill_item") && !isEq) {
                row.addView(TextView(this).apply {
                    text = "-1消費"
                    textSize = 10.5f
                    setTextColor(colorAmber)
                    setBackgroundResource(R.drawable.bg_stepper_btn)
                    setPadding(dp(7), dp(3), dp(7), dp(3))
                    setOnClickListener {
                        val realIdx = ownedInventoryList.indexOfFirst { it.itemId == entry.itemId && it.name == entry.name }
                        if (realIdx >= 0) {
                            val cur = ownedInventoryList[realIdx]
                            if (cur.quantity <= 1) ownedInventoryList.removeAt(realIdx)
                            else ownedInventoryList[realIdx] = cur.copy(quantity = cur.quantity - 1)
                            setDirty(true)
                            renderOwnedInventorySection()
                        }
                    }
                })
            }

            containerOwnedInventory.addView(row)
        }
    }

    // =========================================================================
    // Tab 4: 名誉アイテム動的行
    // =========================================================================
    private fun renderHonorItemsSection() {
        containerHonorItems.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (honorItemList.isEmpty()) {
            containerHonorItems.addView(TextView(this).apply {
                text = "名誉アイテム未登録（「＋ 行追加」または「専用装備を計上」で追加）"
                textSize = 10.5f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            })
            return
        }

        honorItemList.forEachIndexed { idx, hItem ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val etHName = EditText(this).apply {
                setText(hItem.name)
                hint = "名誉アイテム・流派入門・称号名"
                textSize = 12f
                setSingleLine(true)
                setTextColor(colorPrimary)
                setHintTextColor(colorSecondary)
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(dp(8), dp(2), dp(8), dp(2))
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(4) }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        hItem.name = s?.toString()?.trim() ?: ""
                        if (!isBindingUi) setDirty(true)
                    }
                })
            }

            val etHPt = EditText(this).apply {
                setText(hItem.points.toString())
                hint = "点"
                textSize = 12f
                setSingleLine(true)
                gravity = Gravity.CENTER
                inputType = InputType.TYPE_CLASS_NUMBER
                setTextColor(colorPrimary)
                setBackgroundResource(R.drawable.bg_input_box)
                layoutParams = LinearLayout.LayoutParams(dp(58), dp(34)).apply { marginEnd = dp(4) }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        hItem.points = s?.toString()?.trim()?.toIntOrNull() ?: 0
                        if (!isBindingUi) {
                            setDirty(true)
                            recalculateAll()
                        }
                    }
                })
            }

            val btnDel = TextView(this).apply {
                text = "✕"
                textSize = 12.5f
                setTextColor(colorRed)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_input_box)
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(34))
                setOnClickListener {
                    honorItemList.removeAt(idx)
                    setDirty(true)
                    renderHonorItemsSection()
                    recalculateAll()
                }
            }

            row.addView(etHName)
            row.addView(etHPt)
            row.addView(btnDel)
            containerHonorItems.addView(row)
        }
    }

    // =========================================================================
    // ETワンタップ +/- パッド
    // =========================================================================
    private fun buildEtQuickPad() {
        layoutEtPad.removeAllViews()
        etPadRows.clear()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)

        layoutEtPad.addView(TextView(this).apply {
            text = "ワンタップ調整（左：A〜Fダイス値＆ET消費Pt ／ 右：成長回数）"
            textSize = 10.5f
            setTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
        })

        val statNames = listOf("A:器用", "B:敏捷", "C:筋力", "D:生命", "E:知力", "F:精神")
        val afInputs = listOf(etA, etB, etC, etD, etE, etF)
        val growInputs = listOf(etGrowA, etGrowB, etGrowC, etGrowD, etGrowE, etGrowF)

        for (i in 0 until 6) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }
            val lbl = TextView(this).apply {
                text = statNames[i]
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f)
            }
            val btnAfMinus = TextView(this).apply {
                text = "－"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(28))
                setOnClickListener {
                    val cur = afInputs[i].text.toString().toIntOrNull() ?: 0
                    if (cur > 1) afInputs[i].setText((cur - 1).toString())
                }
            }
            val tvVal = TextView(this).apply {
                text = "7"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            }
            val btnAfPlus = TextView(this).apply {
                text = "＋"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorBlue)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(28))
                setOnClickListener {
                    val cur = afInputs[i].text.toString().toIntOrNull() ?: 0
                    if (cur < 24) afInputs[i].setText((cur + 1).toString())
                }
            }
            val tvPt = TextView(this).apply {
                text = "(0pt)"
                textSize = 10.5f
                setTextColor(colorSecondary)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val btnGrowMinus = TextView(this).apply {
                text = "－"
                textSize = 13f
                setTextColor(colorPrimary)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                setOnClickListener {
                    val cur = growInputs[i].text.toString().toIntOrNull() ?: 0
                    if (cur > 0) growInputs[i].setText((cur - 1).toString())
                }
            }
            val tvGrow = TextView(this).apply {
                text = "成0"
                textSize = 11f
                setTextColor(colorPrimary)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(28))
            }
            val btnGrowPlus = TextView(this).apply {
                text = "＋"
                textSize = 13f
                setTextColor(colorBlue)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stepper_btn)
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                setOnClickListener {
                    val cur = growInputs[i].text.toString().toIntOrNull() ?: 0
                    growInputs[i].setText((cur + 1).toString())
                }
            }
            row.addView(lbl)
            row.addView(btnAfMinus)
            row.addView(tvVal)
            row.addView(btnAfPlus)
            row.addView(tvPt)
            row.addView(btnGrowMinus)
            row.addView(tvGrow)
            row.addView(btnGrowPlus)
            layoutEtPad.addView(row)
            etPadRows.add(EtPadRowRefs(lbl, tvVal, tvPt, tvGrow))
        }
    }

    // =========================================================================
    // リアルタイム監視 ＆ ボタンイベント
    // =========================================================================
    private fun setupRealtimeWatchers() {
        val calcInputs = listOf(
            etName, etRace, etRaceAbility, etSin,
            etTec, etPhy, etSpi,
            etA, etB, etC, etD, etE, etF,
            etGrowA, etGrowB, etGrowC, etGrowD, etGrowE, etGrowF,
            etAddA, etAddB, etAddC, etAddD, etAddE, etAddF,
            etVitResistAdd, etMndResistAdd, etHpAdd, etMpAdd,
            etMonsterLoreAdd, etInitiativeAdd, etMobilityAdd,
            etPackTecAdd, etPackAgiAdd, etPackObsAdd, etPackKnoAdd,
            etStatusEffects, etItems,
            etHonor, etDishonorOffset, etDishonor
        )
        val calcWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
        }
        calcInputs.forEach { it.addTextChangedListener(calcWatcher) }

        val dirtyOnlyInputs = listOf(
            etAka, etAkaRuby, etPlayer, etGroup, etTags, etAge, etGender, etBirth,
            etMysticArts, etDeposit, etDebt,
            etRegNote, etAppearanceMemo, etSessionHistory
        )
        val dirtyWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isBindingUi) return
                setDirty(true)
            }
        }
        dirtyOnlyInputs.forEach { it.addTextChangedListener(dirtyWatcher) }

        etFaith.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isBindingUi || isSyncingFaith) return
                isSyncingFaith = true
                val v = s?.toString() ?: ""
                skillRowHolders["lvPri"]?.etPriestFaith?.let { priInput ->
                    if (priInput.text.toString() != v) priInput.setText(v)
                }
                isSyncingFaith = false
                setDirty(true)
            }
        })

        cbShowUnmetLevel.setOnCheckedChangeListener { _, _ ->
            refreshModernTogglePillsUi()
            if (!isBindingUi) setDirty(true)
        }
        cbAllowVagrant.setOnCheckedChangeListener { _, _ ->
            refreshModernTogglePillsUi()
            if (!isBindingUi) setDirty(true)
        }
        cbShowAllFeatLevels.setOnCheckedChangeListener { _, _ ->
            refreshModernTogglePillsUi()
            if (!isBindingUi) renderFeatAndArtSlotsSection()
        }
        cbDisableAutoLang.setOnCheckedChangeListener { _, _ ->
            if (!isBindingUi) {
                setDirty(true)
                renderRaceLanguagesSection()
            }
        }
        cbPhysFang.setOnCheckedChangeListener { _, _ ->
            refreshModernTogglePillsUi()
            if (!isBindingUi) {
                setDirty(true)
                recalculateAll()
            }
        }
        cbPhysTail.setOnCheckedChangeListener { _, _ ->
            refreshModernTogglePillsUi()
            if (!isBindingUi) {
                setDirty(true)
                recalculateAll()
            }
        }
        pillToggleUnmetLevel.setOnClickListener { cbShowUnmetLevel.isChecked = !cbShowUnmetLevel.isChecked }
        pillToggleAllowVagrant.setOnClickListener { cbAllowVagrant.isChecked = !cbAllowVagrant.isChecked }
        pillToggleAllFeatLevels.setOnClickListener { cbShowAllFeatLevels.isChecked = !cbShowAllFeatLevels.isChecked }
        pillTogglePhysFang.setOnClickListener { cbPhysFang.isChecked = !cbPhysFang.isChecked }
        pillTogglePhysTail.setOnClickListener { cbPhysTail.isChecked = !cbPhysTail.isChecked }
    }

    private fun setupButtonActions() {
        ivCharPixelIcon.setOnClickListener {
            val previewSheet = buildSheetFromUi().copy(pixelIconId = "")
            val autoId = PixelArtIconRenderer.resolveForCharacterSheet(previewSheet)
            PixelArtIconRenderer.showSpritePickerDialog(
                context = this,
                currentCustomId = pixelIconIdState,
                autoDetectedId = autoId
            ) { chosenId ->
                pixelIconIdState = chosenId
                setDirty(true)
                recalculateAll()
                Toast.makeText(
                    this,
                    if (chosenId.isEmpty()) "キャラアイコンを自動判定に設定しました" else "キャラアイコンを変更しました",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<Button>(R.id.btn_char_back).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        findViewById<Button>(R.id.btn_char_save).setOnClickListener {
            isCreationMode = false
            saveCurrentCharacter(silent = false)
        }

        btnFinishCreationRegister.setOnClickListener {
            isCreationMode = false
            saveCurrentCharacter(silent = false)
            scrollCharBody.post { scrollCharBody.scrollTo(0, 0) }
        }

        findViewById<View>(R.id.layout_char_header_title)?.setOnClickListener {
            if (activeTabIndex != TAB_INDEX_STATUS) {
                switchTab(TAB_INDEX_STATUS)
            }
        }

        btnCharSelect.setOnClickListener {
            guardUnsavedBefore("キャラクター切替") { showCharacterPicker() }
        }

        val startNewCreationFlow: () -> Unit = {
            guardUnsavedBefore("新規キャラクター作成") {
                isCreationMode = true
                applySheetToUi(CharacterSheet(characterName = "新規冒険者", inParty = true), markDirty = true)
                switchTab(TAB_INDEX_STATUS)
                Toast.makeText(this, "新規作成フォームを開きました", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btn_char_new).setOnClickListener {
            startNewCreationFlow()
        }

        findViewById<Button>(R.id.btn_char_menu)?.setOnClickListener {
            val currentPreview = buildSheetFromUi()
            DataManagementUiHelper.showCharacterSheetMenuBottomSheet(
                ctx = this,
                currentSheet = currentPreview,
                allCharacters = characters,
                isCreationMode = isCreationMode,
                onOpenYutoHub = {
                    DataManagementUiHelper.showYutoSheetHubBottomSheet(
                        ctx = this,
                        characters = characters,
                        currentEditingSheet = currentPreview,
                        onRequestImportYutoFile = { joinParty, overwriteCur ->
                            guardUnsavedBefore("ゆとシートⅡ読込") {
                                pendingYutoImportJoinParty = joinParty
                                pendingYutoImportOverwriteCurrent = overwriteCur
                                importLauncher.launch(arrayOf("application/json", "text/*"))
                            }
                        },
                        onRequestExportYutoFile = { sheetToExport ->
                            val latestSheet = if (sheetToExport.id == currentId) buildSheetFromUi() else sheetToExport
                            pendingYutoExportSheet = latestSheet
                            val fname = latestSheet.characterName.trim().ifEmpty { "sw25_character" }
                            exportLauncher.launch("${fname}.json")
                        },
                        onImportedSheetReady = { imported, _ ->
                            characters = CharacterRepository.loadAll(this)
                            isCreationMode = false
                            applySheetToUi(imported, markDirty = false)
                            refreshSavedCountUi()
                        }
                    )
                },
                onTogglePartyMembership = {
                    inPartyState = !inPartyState
                    val saved = saveCurrentCharacter(silent = true)
                    val msg = if (saved.inParty) "「${saved.characterName}」を出撃パーティへ編成しました" else "「${saved.characterName}」を待機ベンチへ移しました"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                },
                onCreateNewCharacter = {
                    startNewCreationFlow()
                },
                onRequestExportAdventureBackup = {
                    exportAdventureBackupLauncher.launch(AdventureBackupManager.defaultBackupFileName())
                },
                onRequestImportAdventureBackup = {
                    guardUnsavedBefore("冒険データの読込") {
                        importAdventureBackupLauncher.launch(arrayOf("application/json", "text/*"))
                    }
                },
                onDeleteCurrentCharacter = {
                    if (currentId.isNotBlank()) {
                        val deletedId = currentId
                        val deletedName = currentPreview.characterName
                        characters = CharacterRepository.delete(this, deletedId)
                        PresetRepository.onCharacterDeleted(this, deletedId)
                        if (characters.isNotEmpty()) {
                            isCreationMode = false
                            val nextTarget = characters.firstOrNull { it.inParty } ?: characters.first()
                            applySheetToUi(nextTarget, markDirty = false)
                            refreshSavedCountUi()
                            Toast.makeText(this, "「$deletedName」を削除しました", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "「$deletedName」を削除しました", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    }
                }
            )
        }

        findViewById<Button>(R.id.btn_char_delete).setOnClickListener {
            if (currentId.isBlank()) return@setOnClickListener
            val targetName = etName.text.toString().ifBlank { "このキャラクター" }
            AlertDialog.Builder(this)
                .setTitle("削除確認")
                .setMessage("「$targetName」を削除しますか？")
                .setPositiveButton("削除") { _, _ ->
                    val deletedId = currentId
                    characters = CharacterRepository.delete(this, deletedId)
                    PresetRepository.onCharacterDeleted(this, deletedId)
                    if (characters.isNotEmpty()) {
                        isCreationMode = false
                        applySheetToUi(characters.first(), markDirty = false)
                    } else {
                        isCreationMode = true
                        applySheetToUi(CharacterSheet(), markDirty = false)
                    }
                    refreshSavedCountUi()
                    Toast.makeText(this, "削除しました", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        }

        findViewById<Button>(R.id.btn_char_export).setOnClickListener {
            val name = etName.text.toString().trim().ifEmpty { "sw25_character" }
            exportLauncher.launch("${name}.json")
        }

        findViewById<Button>(R.id.btn_char_import).setOnClickListener {
            guardUnsavedBefore("JSON読込") {
                importLauncher.launch(arrayOf("application/json", "text/*"))
            }
        }

        btnToggleProfileMore.setOnClickListener {
            val show = layoutProfileMore.visibility != View.VISIBLE
            layoutProfileMore.visibility = if (show) View.VISIBLE else View.GONE
            btnToggleProfileMore.text = if (show) {
                "▼ 詳細プロフィール（二つ名・PL・年齢・生まれ・信仰・穢れ）を閉じる"
            } else {
                "▶ 詳細プロフィール（二つ名・PL・年齢・生まれ・信仰・穢れ）を展開"
            }
        }

        btnOpenArRacePicker.setOnClickListener {
            showArcaneRelicRacePickerDialog()
        }
        btnOpenBirthPicker.setOnClickListener {
            showBirthTablePickerDialog()
        }
        btnOpenAbyssCursePicker.setOnClickListener {
            showAbyssCursePickerDialog()
        }
        btnToggleRacialForm.setOnClickListener {
            toggleRacialFormState()
        }

        findViewById<Button>(R.id.btn_apply_race).setOnClickListener {
            val race = races.getOrNull(spRacePicker.selectedItemPosition) ?: return@setOnClickListener
            etRace.setText(race.name)
            etTec.setText(race.baseTec.toString())
            etPhy.setText(race.basePhy.toString())
            etSpi.setText(race.baseSpi.toString())
            etRaceAbility.setText(formatJsonNameList(race.featuresJson, "name"))
            etSin.setText(race.taint.toString())
            // レプラカーンの［見えざる手］なら装飾品「他」サブ枠を自動確保
            if (race.name.contains("レプラカーン") && !accessoryItems.any { it.slot == "他" && it.isSubSlot }) {
                accessoryItems.add(MutableAccessory(slot = "他", isSubSlot = true))
                renderAccessoriesSection()
            }
            setDirty(true)
            renderRaceLanguagesSection()
            recalculateAll()
            Toast.makeText(this, "「${race.name}」の基礎値・特徴・初期言語を反映しました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_roll_af_dice).setOnClickListener {
            val race = currentMatchedMasterRace() ?: races.firstOrNull() ?: return@setOnClickListener
            if (spPointBuyMode.selectedItemPosition == 1) {
                etTec.setText(rollDiceExpr("2d").toString())
                etPhy.setText(rollDiceExpr("2d").toString())
                etSpi.setText(rollDiceExpr("2d").toString())
            } else {
                etTec.setText(race.baseTec.toString())
                etPhy.setText(race.basePhy.toString())
                etSpi.setText(race.baseSpi.toString())
            }
            etA.setText(rollDiceExpr(race.diceA).toString())
            etB.setText(rollDiceExpr(race.diceB).toString())
            etC.setText(rollDiceExpr(race.diceC).toString())
            etD.setText(rollDiceExpr(race.diceD).toString())
            etE.setText(rollDiceExpr(race.diceE).toString())
            etF.setText(rollDiceExpr(race.diceF).toString())
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "「${race.name}」のダイス式で能力値を振りました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_set_et_avg).setOnClickListener {
            val race = currentMatchedMasterRace() ?: races.firstOrNull()
            if (race != null && spPointBuyMode.selectedItemPosition == 0) {
                etTec.setText(race.baseTec.toString())
                etPhy.setText(race.basePhy.toString())
                etSpi.setText(race.baseSpi.toString())
            } else if (spPointBuyMode.selectedItemPosition == 1) {
                etTec.setText("7"); etPhy.setText("7"); etSpi.setText("7")
            }
            val initVals = Sw25Calc.defaultEtInitialValues(race)
            val afInputs = listOf(etA, etB, etC, etD, etE, etF)
            initVals.forEachIndexed { i, v -> afInputs[i].setText(v.toString()) }
            layoutEtPad.visibility = View.VISIBLE
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "ETポイント割り振り初期値をセットしました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_open_et_dialog).setOnClickListener {
            val race = currentMatchedMasterRace() ?: races.firstOrNull()
            val raceName = etRace.text.toString().ifBlank { race?.name ?: "人間" }
            val isHumanAdv = spPointBuyMode.selectedItemPosition == 1
            val specs = race?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
            val curAf = listOf(etA, etB, etC, etD, etE, etF).map { it.text.toString().toIntOrNull() ?: 7 }
            val curBase = Triple(
                etTec.text.toString().toIntOrNull() ?: (race?.baseTec ?: 7),
                etPhy.text.toString().toIntOrNull() ?: (race?.basePhy ?: 7),
                etSpi.text.toString().toIntOrNull() ?: (race?.baseSpi ?: 7)
            )
            EpicTreasuryCatalog.showInteractivePointBuyDialog(
                context = this,
                raceName = raceName,
                isHumanAdventurerBirth = isHumanAdv,
                diceSpecs = specs,
                currentAf = curAf,
                currentBaseTps = curBase
            ) { newAf, newBase ->
                val afInputs = listOf(etA, etB, etC, etD, etE, etF)
                newAf.forEachIndexed { idx, v -> afInputs[idx].setText(v.toString()) }
                if (newBase != null) {
                    etTec.setText(newBase.first.toString())
                    etPhy.setText(newBase.second.toString())
                    etSpi.setText(newBase.third.toString())
                } else if (race != null && !isHumanAdv) {
                    etTec.setText(race.baseTec.toString())
                    etPhy.setText(race.basePhy.toString())
                    etSpi.setText(race.baseSpi.toString())
                }
                setDirty(true)
                recalculateAll()
                Toast.makeText(this, "ETポイント割り振りを能力値へ反映しました", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btn_toggle_et_pad).setOnClickListener {
            layoutEtPad.visibility = if (layoutEtPad.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.btn_open_autobuild).setOnClickListener {
            showAutoBuildDialog(fromHomeQuickCreate = false)
        }

        btnRollRandomName.setOnClickListener {
            val variant = currentMatchedVariant() ?: ArcaneRelicRaceCatalog.ALL_VARIANTS.first()
            OutlawProfileDialogs.showRandomNamePickerDialog(
                context = this,
                db = db,
                variant = variant,
                currentGender = etGender.text.toString().trim()
            ) { chosenName, genderUsed, isGemini ->
                etName.setText(chosenName)
                if (etGender.text.toString().isBlank()) {
                    etGender.setText(genderUsed)
                }
                if (isGemini) {
                    opbProvenanceNoteState = OutlawProfileCatalog.BADGE_GEMINI_SUPP
                }
                setDirty(true)
                recalculateAll()
                val tag = OutlawProfileCatalog.provenanceBadge(isGemini)
                Toast.makeText(this, "名前「$chosenName」$tag を反映しました", Toast.LENGTH_SHORT).show()
            }
        }

        btnOpenOpbWorkshop.setOnClickListener {
            val curSheet = saveCurrentCharacter(silent = true)
            StyledChoiceDialog.show(
                context = this,
                title = "🎭 経歴・流派・ブルライト文化・ボトルドール・拡張メニュー",
                options = listOf(
                    "🎭 OPB経歴・パーソナリティ・剣の恩寵ワークショップを開く",
                    "🥋 流派・秘伝ワークショップ（ブルライト新6流派／BM18流派／ユーシズ流派）",
                    "📜 『ブルライト博物誌』地方経験表（全11地域＋6サブ表）を振って経歴に記録",
                    "👗 『ブルライト博物誌』伝統衣装 全7種（選択ルール効果・現地仕立て）",
                    "🕯 『ブルライト博物誌』封呪反転神術・紅血の契約石・奈落教のマント管理",
                    "🧪 『魔導の学府ユーシズ』〈ボトルドール〉入手・強化・個性設定",
                    "📘 MA・OPB詳細ルール（冒険者⇔ヴァグランツ転向／Lv5置換／妖精3・4・6契約／戦旗章・盾徽章）"
                )
            ) { pick ->
                when (pick) {
                    0 -> {
                        val variant = currentMatchedVariant() ?: ArcaneRelicRaceCatalog.ALL_VARIANTS.first()
                        val neighborName = resolveLeftNeighborNameInParty(curSheet.id)
                        OutlawProfileDialogs.showInteractiveOpbWorkshopDialog(
                            context = this,
                            db = db,
                            currentSheet = curSheet,
                            variant = variant,
                            leftNeighborName = neighborName
                        ) { updatedSheet, msg ->
                            applySheetToUi(updatedSheet, markDirty = true)
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                    1 -> MartialSchoolCatalog.showMartialSchoolWorkshopDialog(this, db, curSheet) { updated ->
                        applySheetToUi(updated, markDirty = false)
                    }
                    2 -> BurlightCultureCatalog.showBurlightExperienceDialog(this, db, curSheet) { updated ->
                        applySheetToUi(updated, markDirty = false)
                    }
                    3 -> BurlightCultureCatalog.showBurlightCostumesDialog(this, db, curSheet) { updated ->
                        applySheetToUi(updated, markDirty = false)
                    }
                    4 -> {
                        if (MartialSchoolCatalog.hasSecret(curSheet, "封呪反転攻術")) {
                            BurlightCultureCatalog.showSealCurseInversionDialog(this, db, curSheet) { updated ->
                                applySheetToUi(updated, markDirty = false)
                            }
                        } else {
                            BurlightCultureCatalog.showAbyssMantleAndPactStoneDialog(this, curSheet) { updated ->
                                applySheetToUi(updated, markDirty = false)
                            }
                        }
                    }
                    5 -> MartialSchoolCatalog.showBottleDollDialog(this, curSheet) { updated ->
                        applySheetToUi(updated, markDirty = false)
                    }
                    else -> MartialSchoolCatalog.showMaAndOpbAdvancedRulesDialog(this, curSheet) { updated ->
                        applySheetToUi(updated, markDirty = false)
                    }
                }
            }
        }

        btnRestoreSwordGrace.setOnClickListener {
            if (swordGraceEnabledState) {
                swordGraceAvailableState = !swordGraceAvailableState
                setDirty(true)
                recalculateAll()
                val msg = if (swordGraceAvailableState) {
                    "🗣 名乗り／冒険の宣誓！「剣の恩寵」を獲得（使用可）にしました"
                } else {
                    "「剣の恩寵」を消費済みに切り替えました"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }

        btnOpenActionCheckRoller.setOnClickListener {
            val curSheet = buildSheetFromUi()
            OutlawProfileDialogs.showActionCheckWithSwordGraceDialog(
                context = this,
                currentSheet = curSheet
            ) { mutatedSheet, msg ->
                applySheetToUi(mutatedSheet, markDirty = true)
                saveCurrentCharacter(silent = true)
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }

        btnOpenOpbEquipPack.setOnClickListener {
            val curSheet = buildSheetFromUi()
            OutlawProfileDialogs.showOpbEquipSetPurchaseDialog(
                context = this,
                db = db,
                currentSheet = curSheet
            ) { purchasedSheet, msg ->
                applySheetToUi(purchasedSheet, markDirty = true)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }

        // 🔒直接編集ロック欄タップ時は案内とともに正規の獲得／入出金ダイアログを開く
        val openExpAction = View.OnClickListener { showGainExpDialog() }
        btnGainExpBasic.setOnClickListener(openExpAction)
        btnGainExpSkills.setOnClickListener(openExpAction)
        btnGainExpAssets.setOnClickListener(openExpAction)
        etExp.setOnClickListener {
            Toast.makeText(this, "総経験点は自動集計ロック中です。「＋経験点を獲得」から追加・記録できます", Toast.LENGTH_SHORT).show()
            showGainExpDialog()
        }

        btnAdjustMoneyAssets.setOnClickListener { showAdjustMoneyDialog() }
        etMoney.setOnClickListener {
            Toast.makeText(this, "現在所持金は自動集計ロック中です。ショップ売買または「±所持金入出金」から記録できます", Toast.LENGTH_SHORT).show()
            showAdjustMoneyDialog()
        }

        btnEditInitialReg.setOnClickListener { showInitialRegulationDialog() }

        btnToggleAssetLog.setOnClickListener {
            isAssetLogExpanded = !isAssetLogExpanded
            layoutAssetLogAccordion.visibility = if (isAssetLogExpanded) View.VISIBLE else View.GONE
            updateAssetLogAccordionTitle()
        }

        btnToggleUnlearnedSkills.setOnClickListener {
            hideUnlearnedSkills = !hideUnlearnedSkills
            btnToggleUnlearnedSkills.text = if (hideUnlearnedSkills) {
                "未習得(Lv0)を折りたたむ: ON"
            } else {
                "未習得(Lv0)を折りたたむ: OFF"
            }
            recalculateAll()
        }

        findViewById<Button>(R.id.btn_reset_all_skills).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("全技能リセット")
                .setMessage("すべての冒険者技能レベルを 0 に戻しますか？")
                .setPositiveButton("リセット") { _, _ ->
                    skillLevels.keys.toList().forEach { skillLevels[it] = 0 }
                    setDirty(true)
                    renderFeatAndArtSlotsSection()
                    recalculateAll()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        }

        findViewById<Button>(R.id.btn_add_common_skill).setOnClickListener {
            val totalNow = commonSkillItems.filter { it.name.isNotBlank() }.sumOf { it.level }
            if (totalNow >= 10) {
                Toast.makeText(this, "ET規則: 一般技能の合計レベル上限(10)に達しています", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            commonSkillItems.add(MutableCommonSkill("", 1))
            setDirty(true)
            renderCommonSkillRows()
        }

        findViewById<Button>(R.id.btn_roll_random_common_skill).setOnClickListener {
            val totalNow = commonSkillItems.filter { it.name.isNotBlank() }.sumOf { it.level }
            if (totalNow >= 10) {
                Toast.makeText(this, "ET規則: 一般技能の合計レベル上限(10)に達しています", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val (rollFormula, def) = EpicTreasuryCatalog.rollRandomGeneralSkill()
            val existing = commonSkillItems.firstOrNull { it.name == def.skillName }
            val msg = if (existing != null) {
                if (existing.level < 5) {
                    existing.level += 1
                    "🎲 $rollFormula ⇒ 【${def.skillName}】(${def.tableGroup}表 / 代表職:${def.jobTitle}) が Lv.${existing.level} に上昇しました！"
                } else {
                    "🎲 $rollFormula ⇒ 【${def.skillName}】は既に上限Lv.5のため維持しました。"
                }
            } else {
                commonSkillItems.add(MutableCommonSkill(def.skillName, 1))
                "🎲 $rollFormula ⇒ 【${def.skillName} Lv.1】(${def.tableGroup}表 / 代表職:${def.jobTitle}) を習得しました！"
            }
            setDirty(true)
            renderCommonSkillRows()
            AlertDialog.Builder(this)
                .setTitle("🎲 一般技能無作為決定表（ET p.56）")
                .setMessage("$msg\n\n解説: ${def.summary}")
                .setPositiveButton("OK", null)
                .show()
        }

        findViewById<Button>(R.id.btn_roll_common_skill_check).setOnClickListener {
            val learned = commonSkillItems.filter { it.name.isNotBlank() && it.level > 0 }
            val s = buildSheetFromUi()
            val candidates = if (learned.isNotEmpty()) {
                learned.map { "${it.name} (Lv.${it.level})" to (it.name to it.level) }
            } else {
                listOf("平目判定（一般技能Lv.0）" to ("一般技能なし(平目)" to 0))
            }
            StyledChoiceDialog.show(
                context = this,
                title = "🎲 一般技能判定：使用する一般技能を選択",
                subtitle = "ET p.55: 達成値 ＝ 一般技能レベル ＋ GM指定能力値ボーナス ＋ 2d6",
                options = candidates.map { it.first }
            ) { cIdx ->
                val (skName, skLv) = candidates[cIdx].second
                val statOpts = listOf(
                    "器用度ボーナス (+${s.dexB()}) [手仕事・細工・調理など]" to ("器用度B" to s.dexB()),
                    "敏捷度ボーナス (+${s.agiB()}) [身のこなし・操縦・芸能など]" to ("敏捷度B" to s.agiB()),
                    "筋力ボーナス (+${s.strB()}) [力仕事・鍛冶・農作業など]" to ("筋力B" to s.strB()),
                    "生命力ボーナス (+${s.vitB()}) [持久作業・過酷労働など]" to ("生命力B" to s.vitB()),
                    "知力ボーナス (+${s.intB()}) [知識・学術・商談・鑑定など]" to ("知力B" to s.intB()),
                    "精神力ボーナス (+${s.mndB()}) [交渉・接客・信仰・芸術など]" to ("精神力B" to s.mndB())
                )
                StyledChoiceDialog.show(
                    context = this,
                    title = "組み合わせる能力値ボーナス（$skName Lv.$skLv）",
                    options = statOpts.map { it.first }
                ) { stIdx ->
                    val (bLabel, bVal) = statOpts[stIdx].second
                    val d1 = kotlin.random.Random.nextInt(1, 7)
                    val d2 = kotlin.random.Random.nextInt(1, 7)
                    val sum2d = d1 + d2
                    val isAutoFail = d1 == 1 && d2 == 1
                    val isAutoSuccess = d1 == 6 && d2 == 6
                    val total = if (isAutoFail) 0 else skLv + bVal + sum2d
                    val special = when {
                        isAutoFail -> "\n💥 自動失敗（1ゾロ）！経験点 +50点 を自動記帳しました！"
                        isAutoSuccess -> "\n🌟 自動成功（6ゾロ）！"
                        else -> ""
                    }
                    if (isAutoFail && currentId.isNotBlank()) {
                        val saved = buildSheetFromUi()
                        CharacterRepository.upsert(this, saved)
                        val updated = CharacterRepository.recordCombatFumbleExp(this, saved.id, "一般技能判定($skName)で1ゾロ")
                        if (updated != null) {
                            characters = CharacterRepository.loadAll(this)
                            applySheetToUi(updated, markDirty = false)
                        }
                    }
                    AlertDialog.Builder(this)
                        .setTitle("🎲 一般技能判定結果：$skName")
                        .setMessage("基準値: Lv.$skLv + $bLabel($bVal) = ${skLv + bVal}\nダイス: 2d6 = ($d1, $d2) = $sum2d\n▶ 達成値: 【 $total 】$special")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }

        // 資産・履歴タブの日常イベント表ボタンはホーム画面『☀️ 日常を過ごす』へ統合済みのため撤去

        findViewById<Button>(R.id.btn_add_language).setOnClickListener {
            customLanguages.add(MutableLang("", speak = true, read = false))
            setDirty(true)
            renderCustomLanguagesSection()
        }

        findViewById<Button>(R.id.btn_add_weapon).setOnClickListener {
            val bestSk = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvSho")
                .filter { (skillLevels[it] ?: 0) > 0 }
                .maxByOrNull { skillLevels[it] ?: 0 } ?: "lvFig"
            val defaultCat = when (bestSk) {
                "lvGra" -> "格闘"
                "lvSho" -> if ((skillLevels["lvMag"] ?: 0) > 0) "ガン" else "ボウ"
                else -> "ソード"
            }
            weaponItems.add(MutableWeapon(name = "", usage = "-", k = 0, critical = 12, category = defaultCat, skillKey = bestSk))
            setDirty(true)
            renderWeaponsSection()
            recalculateAll()
        }

        findViewById<Button>(R.id.btn_open_shop_equip).setOnClickListener {
            openShopForCurrentCharacter()
        }

        findViewById<Button>(R.id.btn_open_shop_assets).setOnClickListener {
            openShopForCurrentCharacter()
        }

        findViewById<Button>(R.id.btn_add_armor).setOnClickListener {
            val options = arrayOf(
                "鎧枠を追加（購入した別の非金属鎧／金属鎧を切替登録）",
                "盾枠を追加（購入した別の盾を切替登録）"
            )
            StyledChoiceDialog.Builder(this)
                .setTitle("追加する防具枠の種類を選択")
                .setItems(options) { _, which ->
                    val (role, defaultCat) = if (which == 0) "鎧" to "非金属鎧" else "盾" to "盾" 
                    val newIdx = armorItems.size
                    armorItems.add(MutableArmor(slotRole = role, name = "", category = defaultCat))
                    armorComboItems.firstOrNull()?.let { firstCombo ->
                        val hasSameExclusiveRole = (role == "鎧" || role == "盾") &&
                            firstCombo.checkedIndices.any { armorItems.getOrNull(it)?.slotRole == role }
                        if (!hasSameExclusiveRole) {
                            firstCombo.checkedIndices.add(newIdx)
                        }
                    }
                    setDirty(true)
                    renderArmorsSection()
                    renderArmorCombosSection()
                    recalculateAll()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        }

        findViewById<Button>(R.id.btn_add_armor_combo).setOnClickListener {
            val combo = MutableArmorCombo(checkedIndices = armorItems.indices.toMutableSet())
            sanitizeArmorComboExclusivity(combo)
            armorComboItems.add(combo)
            setDirty(true)
            renderArmorCombosSection()
            recalculateAll()
        }

        findViewById<Button>(R.id.btn_add_extra_other_acc).setOnClickListener {
            accessoryItems.add(MutableAccessory(slot = "他", isSubSlot = true))
            setDirty(true)
            renderAccessoriesSection()
            recalculateAll()
        }

        findViewById<Button>(R.id.btn_add_honor_item).setOnClickListener {
            honorItemList.add(MutableHonorItem("", 0))
            setDirty(true)
            renderHonorItemsSection()
            recalculateAll()
        }

        findViewById<Button>(R.id.btn_sync_dedicated_honor).setOnClickListener {
            var added = 0
            val existingNames = honorItemList.map { it.name }.toMutableSet()
            weaponItems.filter { it.isDedicated }.forEach { w ->
                val label = "専用武器：${w.name.ifBlank { "武器" }}"
                if (label !in existingNames) {
                    honorItemList.add(MutableHonorItem(label, 50))
                    existingNames.add(label)
                    added++
                }
            }
            armorItems.filter { it.isDedicated }.forEach { a ->
                val label = "専用防具：${a.name.ifBlank { a.category }}"
                if (label !in existingNames) {
                    honorItemList.add(MutableHonorItem(label, 50))
                    existingNames.add(label)
                    added++
                }
            }
            accessoryItems.filter { it.dedicatedType.isNotBlank() && it.name.isNotBlank() }.forEach { acc ->
                val label = "専用装飾品(${acc.dedicatedType})：${acc.name}"
                if (label !in existingNames) {
                    honorItemList.add(MutableHonorItem(label, 50))
                    existingNames.add(label)
                    added++
                }
            }
            if (added > 0) {
                setDirty(true)
                renderHonorItemsSection()
                recalculateAll()
                Toast.makeText(this, "専用装備 ${added} 件（各50名誉点）を追加しました", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "未計上の専用装備はありません", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun saveCurrentCharacter(silent: Boolean): CharacterSheet {
        val sheet = buildSheetFromUi()
        currentId = sheet.id
        characters = CharacterRepository.upsert(this, sheet)
        PresetRepository.onCharacterSaved(this, sheet)
        setDirty(false)
        refreshSavedCountUi()
        recalculateAll()
        savedBaselineSheet = buildSheetFromUi()
        if (!silent) {
            Toast.makeText(this, "「${sheet.characterName}」を保存しました", Toast.LENGTH_SHORT).show()
        }
        return sheet
    }

    private fun resolveLeftNeighborNameInParty(targetSheetId: String): String {
        val party = characters.filter { it.inParty }
        if (party.size < 2) return ""
        val idx = party.indexOfFirst { it.id == targetSheetId }
        val leftIdx = if (idx >= 0) (idx - 1 + party.size) % party.size else party.lastIndex
        return party.getOrNull(leftIdx)?.takeIf { it.id != targetSheetId }?.characterName.orEmpty()
    }

    private fun showAutoBuildDialog(fromHomeQuickCreate: Boolean = false) {
        val baseSheet = buildSheetFromUi()
        val curVariant = currentMatchedVariant()
        OutlawProfileDialogs.showOpbBatchBuildConfirmDialog(
            context = this,
            db = db,
            baseSheet = baseSheet,
            defaultVariant = curVariant,
            defaultRandomRace = fromHomeQuickCreate
        ) { report ->
            isCreationMode = false
            applySheetToUi(report.sheet, markDirty = true)
            val saved = saveCurrentCharacter(silent = true)
            Toast.makeText(
                this,
                "✨「${saved.characterName}」(${saved.race})を生成・保存しました！",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /**
     * おまかせ一括作成時、初期所持金(1,200G)の範囲内で役割と筋力に合った装備・道具を自動購入し、所持金から代金を差し引く
     */
    private fun applyAutoBuildEquipmentPurchase(role: String, rolledStr: Int, startingGold: Int): String {
        val catalog = db.loadShopCatalogItems()
        var remainGold = startingGold
        var totalSpent = 0
        val purchasedNames = mutableListOf<String>()

        ownedInventoryList.clear()
        weaponItems.clear()
        armorItems.clear()
        accessoryItems.clear()

        fun tryBuyByName(name: String, qty: Int = 1): Boolean {
            val shopItem = catalog.firstOrNull { it.name == name && it.isForSale && it.basePrice > 0 } ?: return false
            val cost = shopItem.basePrice * qty
            if (cost > remainGold) return false
            remainGold -= cost
            totalSpent += cost
            val idx = ownedInventoryList.indexOfFirst { it.itemId == shopItem.id }
            if (idx >= 0) {
                val cur = ownedInventoryList[idx]
                ownedInventoryList[idx] = cur.copy(quantity = cur.quantity + qty)
            } else {
                ownedInventoryList.add(
                    OwnedItemEntry(
                        itemId = shopItem.id,
                        name = shopItem.name,
                        kind = shopItem.kind,
                        subCategory = shopItem.subCategoryJa,
                        unitPrice = shopItem.basePrice,
                        quantity = qty
                    )
                )
            }
            purchasedNames.add(if (qty > 1) "${shopItem.name}×$qty(${cost}G)" else "${shopItem.name}(${cost}G)")
            return true
        }

        // 1. 共通必需品: 冒険者セット (100G)
        tryBuyByName("冒険者セット")

        val fencerStrLim = (rolledStr + 1) / 2

        when {
            role.contains("グラップラー") -> {
                val punchCandidates = listOf("アイアンナックル", "ハードノッカー", "セスタス")
                val pickedPunch = punchCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 250 }
                }
                if (pickedPunch != null && tryBuyByName(pickedPunch.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedPunch.name, usage = pickedPunch.usage, reqStr = pickedPunch.reqStr,
                            hitMod = pickedPunch.hit, k = pickedPunch.k, critical = pickedPunch.c, extraDb = pickedPunch.db,
                            category = "格闘", skillKey = "lvGra"
                        )
                    )
                }
                val kickCandidates = listOf("シンガード", "スパイクブーツ")
                val pickedKick = kickCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 150 }
                }
                if (pickedKick != null && tryBuyByName(pickedKick.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedKick.name, usage = pickedKick.usage, reqStr = pickedKick.reqStr,
                            hitMod = pickedKick.hit, k = pickedKick.k, critical = pickedKick.c, extraDb = pickedKick.db,
                            category = "格闘", skillKey = "lvGra"
                        )
                    )
                }
                // 投げはグラップラー技能があれば購入不要で使用可能
                allMasterWeapons.firstOrNull { it.name == "投げ" }?.let { th ->
                    weaponItems.add(
                        MutableWeapon(
                            name = th.name, usage = th.usage, reqStr = th.reqStr,
                            hitMod = th.hit, k = th.k, critical = th.c, extraDb = th.db,
                            category = "格闘", skillKey = "lvGra"
                        )
                    )
                }
                val grapArmors = listOf("アラミドコート", "ポイントガード", "クロースアーマー")
                val pickedA = grapArmors.firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 120 }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, "非金属鎧", pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                tryBuyByName("スカウト用ツール")
                tryBuyByName("救命草", 2)
            }

            role.contains("バトルダンサー") -> {
                val wCandidates = listOf("バスタードソード", "ブロードソード", "ロングソード", "サーベル", "ショートソード", "ダガー")
                val pickedW = wCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 220 }
                }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvBat"
                        )
                    )
                }
                val bdArmors = listOf("アラミドコート", "ポイントガード", "クロースアーマー")
                val pickedA = bdArmors.firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 120 }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, "非金属鎧", pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                tryBuyByName("スカウト用ツール")
                tryBuyByName("救命草", 2)
            }

            role.contains("マギテック") -> {
                val gunCandidates = listOf("サーペンタインガン")
                val pickedGun = gunCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 320 }
                }
                if (pickedGun != null && tryBuyByName(pickedGun.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedGun.name, usage = pickedGun.usage, reqStr = pickedGun.reqStr,
                            hitMod = pickedGun.hit, k = pickedGun.k, critical = pickedGun.c, extraDb = pickedGun.db,
                            category = "ガン", skillKey = "lvSho"
                        )
                    )
                }
                if (tryBuyByName("マギスフィア（小）")) {
                    accessoryItems.add(MutableAccessory(slot = "首", name = "マギスフィア（小）", note = "魔動機術の行使に必須"))
                }
                if (tryBuyByName("ガンベルト")) {
                    accessoryItems.add(MutableAccessory(slot = "腰", name = "ガンベルト", note = "弾丸を12発収納"))
                }
                tryBuyByName("弾丸（12個）", 2)
                val pickedA = listOf("ソフトレザー", "クロースアーマー").firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, "非金属鎧", pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                tryBuyByName("魔香草")
            }

            role.contains("ファイター") -> {
                val wCandidates = listOf("ブロードソード", "ロングソード", "サーベル", "ショートソード", "ダガー", "ナイフ")
                val pickedW = wCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvFig"
                        )
                    )
                }
                val aCandidates = listOf("スプリントアーマー", "ハードレザー", "ソフトレザー", "クロースアーマー")
                val pickedA = aCandidates.firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 100 }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, pickedA.displayCategory, pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                val sCandidates = listOf("ラウンドシールド", "バックラー")
                val pickedS = sCandidates.firstNotNullOfOrNull { sn ->
                    allMasterArmors.firstOrNull { it.name == sn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedS != null && tryBuyByName(pickedS.name)) {
                    armorItems.add(MutableArmor("盾", pickedS.name, "盾", pickedS.reqStr, pickedS.eva, pickedS.def))
                }
                tryBuyByName("スカウト用ツール")
                tryBuyByName("救命草", 2)
            }

            role.contains("フェンサー") -> {
                val wCandidates = listOf("サーベル", "レイピア", "エペ", "ショートソード", "スティレット", "ナイフ")
                val pickedW = wCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= fencerStrLim && (it.price ?: 9999) <= remainGold }
                }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvFen"
                        )
                    )
                }
                val aCandidates = listOf("ソフトレザー", "クロースアーマー")
                val pickedA = aCandidates.firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= fencerStrLim && (it.price ?: 9999) <= remainGold }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, pickedA.displayCategory, pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                val pickedS = allMasterArmors.firstOrNull { it.name == "バックラー" && it.reqStr <= fencerStrLim }
                if (pickedS != null && tryBuyByName(pickedS.name)) {
                    armorItems.add(MutableArmor("盾", pickedS.name, "盾", pickedS.reqStr, pickedS.eva, pickedS.def))
                }
                tryBuyByName("スカウト用ツール")
                if (tryBuyByName("巧みの指輪")) {
                    accessoryItems.add(MutableAccessory(slot = "右手", name = "巧みの指輪", note = "@器用度増強+1 器用度+1"))
                }
                tryBuyByName("救命草", 2)
            }

            role.contains("シューター") -> {
                val bowCandidates = listOf("ヘビーボウ", "ロングボウ", "ノーマルボウ", "ショートボウ", "ライトクロスボウ")
                val pickedW = bowCandidates.firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvSho"
                        )
                    )
                    if (tryBuyByName("矢筒")) {
                        accessoryItems.add(MutableAccessory(slot = "背中", name = "矢筒", note = "矢・太矢を12本収納"))
                    }
                    if (pickedW.displayCategory == "クロスボウ") {
                        tryBuyByName("太矢（12本）", 2)
                    } else {
                        tryBuyByName("矢（12本）", 2)
                    }
                }
                val pickedA = listOf("ハードレザー", "ソフトレザー", "クロースアーマー").firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, pickedA.displayCategory, pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                if (tryBuyByName("巧みの指輪")) {
                    accessoryItems.add(MutableAccessory(slot = "右手", name = "巧みの指輪", note = "@器用度増強+1 器用度+1"))
                }
                tryBuyByName("救命草", 2)
            }

            role.contains("プリースト") -> {
                val pickedW = listOf("ヘビーメイス", "ライトメイス", "クォータースタッフ", "マレット").firstNotNullOfOrNull { wn ->
                    allMasterWeapons.firstOrNull { it.name == wn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    val wNote = if (pickedW.name == "クォータースタッフ") "@防護点+1" else ""
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvFig", note = wNote
                        )
                    )
                }
                val pickedA = listOf("スプリントアーマー", "ハードレザー", "ソフトレザー", "クロースアーマー").firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 200 }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, pickedA.displayCategory, pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                if (pickedW?.usage?.contains("2H") != true) {
                    val pickedS = listOf("ラウンドシールド", "バックラー").firstNotNullOfOrNull { sn ->
                        allMasterArmors.firstOrNull { it.name == sn && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold - 150 }
                    }
                    if (pickedS != null && tryBuyByName(pickedS.name)) {
                        armorItems.add(MutableArmor("盾", pickedS.name, "盾", pickedS.reqStr, pickedS.eva, pickedS.def))
                    }
                }
                if (tryBuyByName("聖印")) {
                    accessoryItems.add(MutableAccessory(slot = "首", name = "聖印", note = "神聖魔法の行使に使用"))
                }
                tryBuyByName("魔晶石（3点）")
                tryBuyByName("魔香草")
            }

            else -> {
                // ソーサラー / セージ
                val pickedW = allMasterWeapons.firstOrNull { it.name == "メイジスタッフ" && it.reqStr <= rolledStr }
                if (pickedW != null && tryBuyByName(pickedW.name)) {
                    weaponItems.add(
                        MutableWeapon(
                            name = pickedW.name, usage = pickedW.usage, reqStr = pickedW.reqStr,
                            hitMod = pickedW.hit, k = pickedW.k, critical = pickedW.c, extraDb = pickedW.db,
                            category = pickedW.displayCategory, skillKey = "lvFig", note = "@防護点+1"
                        )
                    )
                }
                val pickedA = listOf("ソフトレザー", "クロースアーマー").firstNotNullOfOrNull { an ->
                    allMasterArmors.firstOrNull { it.name == an && it.reqStr <= rolledStr && (it.price ?: 9999) <= remainGold }
                }
                if (pickedA != null && tryBuyByName(pickedA.name)) {
                    armorItems.add(MutableArmor("鎧", pickedA.name, pickedA.displayCategory, pickedA.reqStr, pickedA.eva, pickedA.def))
                }
                tryBuyByName("魔法の発動体")
                if (tryBuyByName("知性の指輪")) {
                    accessoryItems.add(MutableAccessory(slot = "右手", name = "知性の指輪", note = "@知力増強+1 知力+1"))
                }
                tryBuyByName("魔香草", 2)
            }
        }

        if (weaponItems.isEmpty()) {
            val defaultSk = if (role.contains("フェンサー")) "lvFen" else "lvFig"
            weaponItems.add(
                MutableWeapon(
                    name = "パンチ", usage = "1H拳", reqStr = 0,
                    hitMod = 0, k = 0, critical = 12, extraDb = 0,
                    category = "格闘", skillKey = defaultSk
                )
            )
        }
        if (armorItems.none { it.slotRole == "鎧" }) {
            armorItems.add(0, MutableArmor(slotRole = "鎧", category = "非金属鎧"))
        }
        if (armorItems.none { it.slotRole == "盾" }) {
            armorItems.add(MutableArmor(slotRole = "盾", category = "盾"))
        }

        initialExpState = 3000
        earnedExpState = 0
        fumbleExpState = 0
        moneyState = remainGold
        assetLogList.add(
            0,
            AssetLogEntry(
                timestamp = CharacterRepository.nowTimestamp(),
                source = "自動/初期作成",
                expDelta = 0,
                expAfter = 3000,
                moneyDelta = -totalSpent,
                moneyAfter = remainGold,
                reason = "おまかせ一括ビルド装備購入（初期${fmtNum(startingGold)}G → 支払${fmtNum(totalSpent)}G）"
            )
        )
        etExp.setText(fmtNum(3000))
        etMoney.setText(fmtNum(remainGold))
        renderAssetLogsSection()
        armorComboItems.clear()
        armorComboItems.add(MutableArmorCombo(checkedIndices = armorItems.indices.toMutableSet()))

        renderWeaponsSection()
        renderArmorsSection()
        renderArmorCombosSection()
        renderAccessoriesSection()
        renderOwnedInventorySection()

        return "初期${fmtNum(startingGold)}Gから装備代 ${fmtNum(totalSpent)}G を支払い購入・装備しました（残金 ${fmtNum(remainGold)}G）"
    }

    private fun rollDiceExpr(expr: String): Int {
        val (count, bonus) = Sw25Calc.parseDiceSpec(expr)
        var sum = 0
        repeat(count) { sum += Random.nextInt(1, 7) }
        return sum + bonus
    }

    private fun formatJsonNameList(jsonStr: String, objKey: String? = null): String {
        return try {
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).mapNotNull { i ->
                if (objKey == null) arr.optString(i).takeIf { it.isNotBlank() }
                else arr.optJSONObject(i)?.optString(objKey)?.takeIf { it.isNotBlank() }
            }.joinToString(" / ")
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseStringSetFromJson(jsonStr: String): Set<String> {
        return try {
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun refreshSavedCountUi() {
        btnCharSelect.text = "👥${characters.size}"
    }

    private fun showCharacterPicker() {
        DataManagementUiHelper.showModernCharacterSwitcherBottomSheet(
            ctx = this,
            characters = characters,
            currentId = currentId,
            onSelectCharacter = { picked ->
                isCreationMode = false
                applySheetToUi(picked, markDirty = false)
            },
            onCreateNewCharacter = {
                isCreationMode = true
                applySheetToUi(CharacterSheet(characterName = "新規冒険者", inParty = true), markDirty = true)
                switchTab(TAB_INDEX_STATUS)
                Toast.makeText(this, "新規作成フォームを開きました", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // =========================================================================
    // CharacterSheet ⇔ UI 変換
    // =========================================================================
    private fun applySheetToUi(s: CharacterSheet, markDirty: Boolean) {
        isBindingUi = true
        try {
            currentId = s.id
            inPartyState = s.inParty
            sampleOriginIdState = s.sampleOriginId
            mountConfigState = s.mountConfig
            golemConfigState = s.golemConfig
            undeadConfigState = s.undeadConfig
            bardPetsState = s.bardPets
            familiarConfigState = s.familiarConfig
            doorImpConfigState = s.doorImpConfig
            bottleDollConfigState = s.bottleDollConfig
            fairyContractPatternState = s.fairyContractPattern
            vagrantLv5LootFeatState = s.vagrantLv5LootFeat
            isVagrantState = s.isVagrant
            opbCategoryTypeState = s.opbCategoryType
            opbEnvironmentState = s.opbEnvironment
            opbChildhoodState = s.opbChildhood
            opbAdolescenceState = s.opbAdolescence
            opbYoungAdultState = s.opbYoungAdult
            opbHappeningsState = s.opbHappenings
            opbReasonState = s.opbReason
            opbProvenanceNoteState = s.opbProvenanceNote
            personalityCreed1State = s.personalityCreed1
            personalityCreed2State = s.personalityCreed2
            personalityPrideState = s.personalityPride
            neighborRelationState = s.neighborRelation
            swordGraceEnabledState = s.swordGraceEnabled
            swordGraceAvailableState = s.swordGraceAvailable
            swordGracePhraseState = s.swordGracePhrase
            pixelIconIdState = s.pixelIconId

            etName.setText(s.characterName)
            etGroup.setText(s.group)
            etTags.setText(s.tags)
            etAka.setText(s.aka)
            etAkaRuby.setText(s.akaRuby)
            etPlayer.setText(s.playerName)
            initialExpState = s.initialExp
            earnedExpState = s.earnedExp
            fumbleExpState = s.fumbleExp
            moneyState = s.money
            assetLogList.clear()
            assetLogList.addAll(s.assetLogs)
            isAssetLogExpanded = false
            layoutAssetLogAccordion.visibility = View.GONE
            etExp.setText(fmtNum(s.initialExp + s.earnedExp + s.fumbleExp))
            etMoney.setText(fmtNum(s.money))
            renderAssetLogsSection()
            etDeposit.setText(s.deposit.toString())
            etDebt.setText(s.debt.toString())
            etHonor.setText(s.honor.toString())
            etDishonorOffset.setText(s.dishonorOffset.toString())
            etDishonor.setText(s.dishonor.toString())
            etRegNote.setText(s.regulationNote)

            val rankIdx = Sw25Calc.ADVENTURER_RANKS.indexOfFirst { it.first == s.adventurerRank }
            spAdventurerRank.setSelection(if (rankIdx >= 0) rankIdx else 0)
            val barbIdx = Sw25Calc.BARBAROS_RANKS.indexOfFirst { it.first == s.barbarosRank }
            spBarbarosRank.setSelection(if (barbIdx >= 0) barbIdx else 0)

            etRace.setText(s.race)
            val raceIdx = races.indexOfFirst { it.name == s.race || s.race.contains(it.name) }
            if (raceIdx >= 0) spRacePicker.setSelection(raceIdx)

            etRaceAbility.setText(s.raceAbility)
            etAge.setText(s.age)
            etGender.setText(s.gender)
            etSin.setText(s.sin.toString())
            etBirth.setText(s.birth)
            etFaith.setText(s.faith, false)
            skillRowHolders["lvPri"]?.etPriestFaith?.setText(s.faith, false)

            etTec.setText(s.sttBaseTec.toString())
            etPhy.setText(s.sttBasePhy.toString())
            etSpi.setText(s.sttBaseSpi.toString())
            etA.setText(s.sttBaseA.toString())
            etB.setText(s.sttBaseB.toString())
            etC.setText(s.sttBaseC.toString())
            etD.setText(s.sttBaseD.toString())
            etE.setText(s.sttBaseE.toString())
            etF.setText(s.sttBaseF.toString())

            etGrowA.setText(s.sttGrowA.toString())
            etGrowB.setText(s.sttGrowB.toString())
            etGrowC.setText(s.sttGrowC.toString())
            etGrowD.setText(s.sttGrowD.toString())
            etGrowE.setText(s.sttGrowE.toString())
            etGrowF.setText(s.sttGrowF.toString())

            etAddA.setText(s.sttAddA.toString())
            etAddB.setText(s.sttAddB.toString())
            etAddC.setText(s.sttAddC.toString())
            etAddD.setText(s.sttAddD.toString())
            etAddE.setText(s.sttAddE.toString())
            etAddF.setText(s.sttAddF.toString())

            etVitResistAdd.setText(s.vitResistAdd.toString())
            etMndResistAdd.setText(s.mndResistAdd.toString())
            etHpAdd.setText(s.hpAdd.toString())
            etMpAdd.setText(s.mpAdd.toString())

            spPointBuyMode.setSelection(if (s.pointBuyMode == "et_adventurer") 1 else 0)

            CharacterSheet.SKILL_DEFS.forEach { def ->
                skillLevels[def.key] = s.skillLevel(def.key)
            }

            commonSkillItems.clear()
            s.commonSkills.forEach { commonSkillItems.add(MutableCommonSkill(it.name, it.level)) }
            renderCommonSkillRows()

            cbShowUnmetLevel.isChecked = s.showUnmetRequirements
            cbAllowVagrant.isChecked = s.allowVagrantFeats || s.isVagrant

            featSlotValues.clear()
            featSlotValues.putAll(s.featSlots)
            legacyCombatFeatsFallback = s.combatFeatsText

            artSlotValues.clear()
            s.artSlots.forEach { (k, list) -> artSlotValues[k] = list.toMutableList() }
            legacyCraftsFallback = s.craftsText
            renderFeatAndArtSlotsSection()

            cbDisableAutoLang.isChecked = s.disableAutoRaceLang
            cbPhysFang.isChecked = s.hasPhysicalFang
            cbPhysTail.isChecked = s.hasPhysicalTail
            renderRaceLanguagesSection()

            customLanguages.clear()
            s.languages.forEach { customLanguages.add(MutableLang(it.name, it.speak, it.read)) }
            renderCustomLanguagesSection()

            etMonsterLoreAdd.setText(s.monsterLoreAdd.toString())
            etInitiativeAdd.setText(s.initiativeAdd.toString())
            etMobilityAdd.setText(s.mobilityAdd.toString())
            etPackTecAdd.setText(s.packTecAdd.toString())
            etPackAgiAdd.setText(s.packAgiAdd.toString())
            etPackObsAdd.setText(s.packObsAdd.toString())
            etPackKnoAdd.setText(s.packKnoAdd.toString())

            etMysticArts.setText(s.mysticArtsText)
            etStatusEffects.setText(s.statusEffectNote)
            etItems.setText(s.itemsText)
            etAppearanceMemo.setText(s.appearanceMemo)
            etSessionHistory.setText(s.sessionHistoryText)

            weaponItems.clear()
            s.weapons.forEach { w ->
                val resolvedCat = when {
                    w.category.isNotBlank() -> w.category
                    w.name.isNotBlank() -> allMasterWeapons.firstOrNull { it.name == w.name }?.displayCategory ?: "ソード"
                    else -> "ソード"
                }
                weaponItems.add(
                    MutableWeapon(
                        name = w.name,
                        usage = w.usage,
                        reqStr = w.reqStr,
                        hitMod = w.hitMod,
                        k = w.k,
                        critical = w.critical,
                        extraDb = w.extraDb,
                        category = resolvedCat,
                        skillKey = w.skillKey,
                        note = w.note,
                        isDedicated = w.isDedicated
                    )
                )
            }
            renderWeaponsSection()

            armorItems.clear()
            s.armors.forEachIndexed { idx, a ->
                val (role, normCat) = inferArmorRoleAndCategory(idx, a.category, a.name)
                armorItems.add(
                    MutableArmor(
                        slotRole = role,
                        name = a.name,
                        category = normCat,
                        reqStr = a.reqStr,
                        evaMod = a.evaMod,
                        defPoint = a.defPoint,
                        note = a.note,
                        isDedicated = a.isDedicated
                    )
                )
            }
            armorItems.removeAll { it.slotRole == "他" && it.name.isBlank() && it.defPoint == 0 && it.evaMod == 0 }
            if (armorItems.none { it.slotRole == "鎧" }) {
                armorItems.add(0, MutableArmor(slotRole = "鎧", category = "非金属鎧"))
            }
            if (armorItems.none { it.slotRole == "盾" }) {
                armorItems.add(MutableArmor(slotRole = "盾", category = "盾"))
            }
            renderArmorsSection()

            armorComboItems.clear()
            s.armorCombos.forEach { c ->
                armorComboItems.add(
                    MutableArmorCombo(
                        skillKey = c.skillKey,
                        checkedIndices = c.checkedIndices.toMutableSet(),
                        note = c.note
                    )
                )
            }
            renderArmorCombosSection()

            accessoryItems.clear()
            s.accessories.forEach { acc ->
                accessoryItems.add(
                    MutableAccessory(
                        slot = acc.slot,
                        name = acc.name,
                        note = acc.note,
                        isSubSlot = acc.isSubSlot,
                        dedicatedType = acc.dedicatedType
                    )
                )
            }
            renderAccessoriesSection()

            ownedInventoryList.clear()
            s.ownedInventory.filter { it.quantity > 0 }.forEach { ownedInventoryList.add(it) }
            currentRegionIdState = s.currentRegionId
            renderOwnedInventorySection()

            honorItemList.clear()
            s.honorItems.forEach { h -> honorItemList.add(MutableHonorItem(h.name, h.points)) }
            renderHonorItemsSection()
        } finally {
            isBindingUi = false
        }
        setDirty(markDirty)
        recalculateAll()
        savedBaselineSheet = if (markDirty) null else buildSheetFromUi()
    }

    private fun buildSheetFromUi(): CharacterSheet {
        fun EditText.num(): Int = text.toString().trim().toIntOrNull() ?: 0
        fun EditText.str(): String = text.toString().trim()

        val activeSkills = skillLevels.filterValues { it > 0 }
        val validCommons = commonSkillItems
            .filter { it.name.isNotBlank() }
            .map { CommonSkillEntry(it.name.trim(), it.level.coerceIn(1, 15)) }

        val curAdvLv = activeSkills.values.maxOrNull() ?: 0
        val cleanFeatSlots = featSlotValues.filter { (k, v) ->
            if (v.isBlank()) false
            else if (k == "bat") (activeSkills["lvBat"] ?: 0) >= 1
            else (k.toIntOrNull() ?: 99) <= (if (cbShowAllFeatLevels.isChecked) maxOf(17, curAdvLv) else curAdvLv)
        }
        val activeFeatStrForCap = cleanFeatSlots.filter { (k, _) -> k == "bat" || (k.toIntOrNull() ?: 99) <= curAdvLv }.values.joinToString("\n")
        val capSongBonus = when {
            activeFeatStrForCap.contains("呪歌追加Ⅲ") || activeFeatStrForCap.contains("呪歌追加III") -> 3
            activeFeatStrForCap.contains("呪歌追加Ⅱ") || activeFeatStrForCap.contains("呪歌追加II") -> 2
            activeFeatStrForCap.contains("呪歌追加Ⅰ") || activeFeatStrForCap.contains("呪歌追加I") || activeFeatStrForCap.contains("呪歌追加") -> 1
            else -> 0
        }
        val capWarBonus = when {
            activeFeatStrForCap.contains("鼓咆陣率追加Ⅲ") || activeFeatStrForCap.contains("鼓咆陣率追加III") -> 3
            activeFeatStrForCap.contains("鼓咆陣率追加Ⅱ") || activeFeatStrForCap.contains("鼓咆陣率追加II") -> 2
            activeFeatStrForCap.contains("鼓咆陣率追加Ⅰ") || activeFeatStrForCap.contains("鼓咆陣率追加I") || activeFeatStrForCap.contains("鼓咆陣率追加") -> 1
            else -> 0
        }
        fun maxCapForArt(artKey: String): Int {
            val skKey = when (artKey) {
                "練技" -> "lvEnh"; "呪歌" -> "lvBar"; "騎芸" -> "lvRid"
                "賦術" -> "lvAlc"; "鼓咆" -> "lvWar"; "相域" -> "lvGeo"
                else -> ""
            }
            val lv = activeSkills[skKey] ?: 0
            if (lv <= 0) return 0
            return when (artKey) {
                "呪歌" -> lv + capSongBonus
                "鼓咆" -> lv + capWarBonus
                else -> lv
            }
        }
        val cleanArtSlots = artSlotValues
            .mapValues { (artKey, list) ->
                val cap = maxCapForArt(artKey)
                if (cap <= 0) emptyList()
                else {
                    val seen = LinkedHashSet<String>()
                    list.take(cap).map { it.trim() }.filter { raw ->
                        val c = raw.removePrefix("【").removeSuffix("】").trim()
                        c.isNotEmpty() && seen.add(c)
                    }
                }
            }
            .filterValues { it.isNotEmpty() }

        val validLangs = customLanguages
            .filter { it.name.isNotBlank() }
            .map { LanguageEntry(it.name.trim(), it.speak, it.read) }

        val maxArmorIdx = (armorItems.size - 1).coerceAtLeast(0)
        val combos = armorComboItems.map { it.toEntry(maxArmorIdx) }
            .ifEmpty { listOf(ArmorComboEntry(checkedIndices = armorItems.indices.toList())) }
        val primaryChecked = combos.first().checkedIndices.toSet()

        val builtWeapons = weaponItems.map { it.toEntry() }
            .ifEmpty {
                listOf(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
            }
        val builtArmors = armorItems.mapIndexed { idx, a -> a.toEntry(equipped = idx in primaryChecked) }
        val builtAccs = accessoryItems.map { it.toEntry() }
        val builtHonors = honorItemList
            .filter { it.name.isNotBlank() || it.points != 0 }
            .map { it.toEntry() }

        val computedTotalExp = initialExpState + earnedExpState + fumbleExpState
        val advRankName = Sw25Calc.ADVENTURER_RANKS.getOrNull(spAdventurerRank.selectedItemPosition)?.first ?: ""
        val barbRankName = Sw25Calc.BARBAROS_RANKS.getOrNull(spBarbarosRank.selectedItemPosition)?.first ?: ""

        val tempSheet = CharacterSheet(
            id = currentId.ifBlank { UUID.randomUUID().toString() },
            group = etGroup.str().ifEmpty { "pc" },
            tags = etTags.str(),
            characterName = etName.str().ifEmpty { "名称未入力" },
            aka = etAka.str(),
            akaRuby = etAkaRuby.str(),
            playerName = etPlayer.str(),
            exp = computedTotalExp,
            money = moneyState,
            deposit = etDeposit.num(),
            debt = etDebt.num(),
            honor = etHonor.num(),
            dishonor = etDishonor.num(),
            adventurerRank = advRankName,
            regulationNote = etRegNote.str(),
            race = etRace.str().ifEmpty { "人間" },
            raceAbility = etRaceAbility.str(),
            age = etAge.str(),
            gender = etGender.str(),
            sin = etSin.num(),
            birth = etBirth.str(),
            faith = etFaith.str(),
            sttBaseTec = etTec.num(),
            sttBasePhy = etPhy.num(),
            sttBaseSpi = etSpi.num(),
            sttBaseA = etA.num(),
            sttBaseB = etB.num(),
            sttBaseC = etC.num(),
            sttBaseD = etD.num(),
            sttBaseE = etE.num(),
            sttBaseF = etF.num(),
            sttGrowA = etGrowA.num(),
            sttGrowB = etGrowB.num(),
            sttGrowC = etGrowC.num(),
            sttGrowD = etGrowD.num(),
            sttGrowE = etGrowE.num(),
            sttGrowF = etGrowF.num(),
            sttAddA = etAddA.num(),
            sttAddB = etAddB.num(),
            sttAddC = etAddC.num(),
            sttAddD = etAddD.num(),
            sttAddE = etAddE.num(),
            sttAddF = etAddF.num(),
            vitResistAdd = etVitResistAdd.num(),
            mndResistAdd = etMndResistAdd.num(),
            hpAdd = etHpAdd.num(),
            mpAdd = etMpAdd.num(),
            skills = activeSkills,
            commonClassesText = validCommons.joinToString(" / ") { "${it.name} ${it.level}" },
            combatFeatsText = legacyCombatFeatsFallback,
            mysticArtsText = etMysticArts.str(),
            craftsText = legacyCraftsFallback,
            languagesText = validLangs.joinToString(" / ") { l ->
                val mode = listOfNotNull(if (l.speak) "会話" else null, if (l.read) "読文" else null).joinToString("・")
                if (mode.isNotEmpty()) "${l.name}（$mode）" else l.name
            },
            statusEffectNote = etStatusEffects.str(),
            itemsText = etItems.str(),
            honorItemsText = builtHonors.joinToString("\n") { "${it.name} (${it.points}点)" },
            appearanceMemo = etAppearanceMemo.str(),
            sessionHistoryText = etSessionHistory.str(),
            weapons = builtWeapons,
            armors = builtArmors,
            accessories = builtAccs,
            commonSkills = validCommons,
            monsterLoreAdd = etMonsterLoreAdd.num(),
            initiativeAdd = etInitiativeAdd.num(),
            mobilityAdd = etMobilityAdd.num(),
            packTecAdd = etPackTecAdd.num(),
            packAgiAdd = etPackAgiAdd.num(),
            packObsAdd = etPackObsAdd.num(),
            packKnoAdd = etPackKnoAdd.num(),
            pointBuyMode = if (spPointBuyMode.selectedItemPosition == 1) "et_adventurer" else "et_normal",
            featSlots = cleanFeatSlots,
            allowVagrantFeats = cbAllowVagrant.isChecked || isVagrantState,
            showUnmetRequirements = cbShowUnmetLevel.isChecked,
            artSlots = cleanArtSlots,
            languages = validLangs,
            disableAutoRaceLang = cbDisableAutoLang.isChecked,
            armorCombos = combos,
            barbarosRank = barbRankName,
            honorItems = builtHonors,
            dishonorOffset = etDishonorOffset.num(),
            ownedInventory = ownedInventoryList.filter { it.quantity > 0 },
            inventoryInitialized = true,
            currentRegionId = currentRegionIdState,
            hasPhysicalFang = cbPhysFang.isChecked,
            hasPhysicalTail = cbPhysTail.isChecked,
            initialExp = initialExpState,
            earnedExp = earnedExpState,
            fumbleExp = fumbleExpState,
            assetLogs = assetLogList.toList(),
            inParty = inPartyState,
            sampleOriginId = sampleOriginIdState,
            mountConfig = mountConfigState,
            golemConfig = golemConfigState,
            undeadConfig = undeadConfigState,
            bardPets = bardPetsState,
            familiarConfig = familiarConfigState,
            doorImpConfig = doorImpConfigState,
            isVagrant = isVagrantState,
            opbCategoryType = opbCategoryTypeState,
            opbEnvironment = opbEnvironmentState,
            opbChildhood = opbChildhoodState,
            opbAdolescence = opbAdolescenceState,
            opbYoungAdult = opbYoungAdultState,
            opbHappenings = opbHappeningsState,
            opbReason = opbReasonState,
            opbProvenanceNote = opbProvenanceNoteState,
            personalityCreed1 = personalityCreed1State,
            personalityCreed2 = personalityCreed2State,
            personalityPride = personalityPrideState,
            neighborRelation = neighborRelationState,
            swordGraceEnabled = swordGraceEnabledState,
            swordGraceAvailable = swordGraceAvailableState,
            swordGracePhrase = swordGracePhraseState,
            pixelIconId = pixelIconIdState,
            bottleDollConfig = bottleDollConfigState,
            fairyContractPattern = fairyContractPatternState,
            vagrantLv5LootFeat = vagrantLv5LootFeatState
        )

        val syncedFeats = tempSheet.effectiveCombatFeats()

        val syncedCrafts = cleanArtSlots.entries.flatMap { (t, list) -> list.map { "[$t] $it" } }

        return tempSheet.copy(
            combatFeatsText = if (syncedFeats.isNotEmpty()) syncedFeats.joinToString("\n") else legacyCombatFeatsFallback,
            craftsText = if (syncedCrafts.isNotEmpty()) syncedCrafts.joinToString("\n") else legacyCraftsFallback
        )
    }

    // =========================================================================
    // リアルタイム全自動計算・UI反映（インプレースTextView更新でフォーカス維持）
    // =========================================================================
    private fun recalculateAll() {
        val s = buildSheetFromUi()
        val at = s.globalAtMods()
        val matchedVariant = currentMatchedVariant()
        val matchedRace = currentMatchedMasterRace()
        val unselectableSet = matchedVariant?.unselectableSkillNames()?.toSet()
            ?: matchedRace?.let { parseStringSetFromJson(it.unselectableSkillsJson) }
            ?: emptySet()
        updateArcaneRelicRaceCardUi(s, matchedVariant)
        updateOpbProfileSummaryUi(s)
        renderCompanionsPanelUi(s)
        if (activeTabIndex == TAB_INDEX_MAGIC) {
            renderMagicSubTabUi(s)
        }

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        val advLv = s.adventurerLevel()
        val usedExp = s.usedExp()
        val remExp = s.remainingExp()

        // 1. 固定ヘッダー更新
        val rawName = etName.text.toString().trim()
        PixelArtIconRenderer.updateAvatarImageView(this, ivCharPixelIcon, PixelArtIconRenderer.resolveForCharacterSheet(s))
        tvHeaderTitle.text = if (rawName.isEmpty()) "（名称未入力）" else rawName
        val availGrowHeader = if (!isCreationMode) CharacterGrowthEngine.availableAbilityGrowthCount(this, s) else 0
        val growTagHeader = if (availGrowHeader > 0) "  |  🌟成長${availGrowHeader}回" else ""
        val topSkillHeader = s.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " / $it" else "" }
        tvHeaderSubtitle.text = "Lv.$advLv / ${s.race}$topSkillHeader  |  ${fmtNum(s.money)}G  |  残EXP ${fmtNum(remExp)}$growTagHeader"
        tvHeaderSubtitle.setTextColor(if (remExp < 0) colorRed else colorSecondary)

        // 1.5 キャラクター作成モード vs 登録後モダンステータス＆成長ビューの切替
        if (isCreationMode) {
            containerBasicCreationMode.visibility = View.VISIBLE
            containerBasicRegisteredMode.visibility = View.GONE
        } else {
            containerBasicCreationMode.visibility = View.GONE
            containerBasicRegisteredMode.visibility = View.VISIBLE
            CharacterGrowthEngine.renderRegisteredBasicView(
                ctx = this,
                container = containerBasicRegisteredMode,
                sheet = s,
                raceSummaryText = tvArRaceSummaryCard.text?.toString().orEmpty(),
                opbSummaryText = tvOpbProfileSummaryCard.text?.toString().orEmpty(),
                showRacialFormToggle = btnToggleRacialForm.visibility == View.VISIBLE,
                racialFormLabel = btnToggleRacialForm.text?.toString().orEmpty(),
                onToggleRacialForm = { btnToggleRacialForm.performClick() },
                onRestoreSwordGrace = { btnRestoreSwordGrace.performClick() },
                onPickAvatar = { ivCharPixelIcon.performClick() },
                onEditProfileBasics = { newName, newAka, newAkaRuby, newAge, newGender, newFaith, newSin ->
                    isBindingUi = true
                    try {
                        etName.setText(newName)
                        etAka.setText(newAka)
                        etAkaRuby.setText(newAkaRuby)
                        etAge.setText(newAge)
                        etGender.setText(newGender)
                        etFaith.setText(newFaith, false)
                        skillRowHolders["lvPri"]?.etPriestFaith?.setText(newFaith, false)
                        etSin.setText(newSin.toString())
                    } finally {
                        isBindingUi = false
                    }
                    saveCurrentCharacter(silent = false)
                },
                onApplyUpdatedSheet = { updatedSheet ->
                    characters = CharacterRepository.loadAll(this)
                    applySheetToUi(updatedSheet, markDirty = false)
                },
                onOpenGainExp = { showGainExpDialog() },
                onJumpToFeatsTab = { switchTab(TAB_INDEX_CHECKS) },
                onOpenManualCreationEditor = {
                    isCreationMode = true
                    recalculateAll()
                },
                onJumpToSkillsTab = { switchTab(TAB_INDEX_SKILLS) },
                onJumpToEquipTab = { switchTab(TAB_INDEX_EQUIP) },
                onJumpToMagicTab = { switchTab(TAB_INDEX_MAGIC) }
            )
        }

        // 2. 能力値マトリクス ＆ @常時補正バナー更新
        val diceSpecs = matchedRace?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
        val diceLetters = listOf("A", "B", "C", "D", "E", "F")
        val lblViews = listOf(tvLblA, tvLblB, tvLblC, tvLblD, tvLblE, tvLblF)
        for (i in 0 until 6) lblViews[i].text = "${diceLetters[i]} (${diceSpecs[i]})"

        fun fmtStatTotal(baseOnly: Int, total: Int): String =
            if (total == baseOnly) "$total" else "$total($baseOnly)"

        tvBaseDex.text = fmtStatTotal(s.dexBaseOnly(), s.dex())
        tvBaseAgi.text = fmtStatTotal(s.agiBaseOnly(), s.agi())
        tvBaseStr.text = fmtStatTotal(s.strBaseOnly(), s.str())
        tvBaseVit.text = fmtStatTotal(s.vitBaseOnly(), s.vit())
        tvBaseInt.text = fmtStatTotal(s.intBaseOnly(), s.intel())
        tvBaseMnd.text = fmtStatTotal(s.mndBaseOnly(), s.mnd())

        tvBonusDex.text = s.dexB().toString()
        tvBonusAgi.text = s.agiB().toString()
        tvBonusStr.text = s.strB().toString()
        tvBonusVit.text = s.vitB().toString()
        tvBonusInt.text = s.intB().toString()
        tvBonusMnd.text = s.mndB().toString()

        tvGrowSum.text = s.growthTotal().toString()

        if (at.isEmpty() && s.dedicatedAccessoryHpBonus() == 0 && s.dedicatedAccessoryMpBonus() == 0 &&
            s.brandVitBonus() == 0 && s.brandMndBonus() == 0
        ) {
            tvGlobalAtBanner.visibility = View.GONE
        } else {
            val dedParts = mutableListOf<String>()
            if (s.dedicatedAccessoryHpBonus() > 0) dedParts.add("専用装飾HP+2")
            if (s.dedicatedAccessoryMpBonus() > 0) dedParts.add("専用装飾MP+2")
            if (s.brandVitBonus() > 0) dedParts.add("スマルティエ生命力+${s.brandVitBonus()}")
            if (s.brandMndBonus() > 0) dedParts.add("ラル＝ヴェイネ精神力+${s.brandMndBonus()}")
            if (!at.isEmpty()) dedParts.add("@補正: ${at.toSummaryText()}")
            tvGlobalAtBanner.visibility = View.VISIBLE
            tvGlobalAtBanner.text = dedParts.joinToString("  |  ")
        }

        // ETポイント割り振り
        val afVals = listOf(s.sttBaseA, s.sttBaseB, s.sttBaseC, s.sttBaseD, s.sttBaseE, s.sttBaseF)
        val growVals = listOf(s.sttGrowA, s.sttGrowB, s.sttGrowC, s.sttGrowD, s.sttGrowE, s.sttGrowF)
        val afPtTotal = Sw25Calc.calcEtTotalAfPoints(matchedRace, afVals)
        if (afPtTotal == null) {
            tvPtAf.text = "×"
            tvPtAf.setTextColor(colorAmber)
        } else {
            val sign = if (afPtTotal > 0) "+" else ""
            tvPtAf.text = "${sign}${afPtTotal} pt"
            tvPtAf.setTextColor(if (afPtTotal <= 0) colorGreen else colorRed)
        }

        if (s.pointBuyMode == "et_adventurer") {
            val basePt = Sw25Calc.calcEtTotalBasePoints(s.sttBaseTec, s.sttBasePhy, s.sttBaseSpi)
            if (basePt == null) {
                tvPtBase.text = "×"
                tvPtBase.setTextColor(colorAmber)
            } else {
                val sign = if (basePt > 0) "+" else ""
                tvPtBase.text = "${sign}${basePt} pt"
                tvPtBase.setTextColor(if (basePt <= 0) colorGreen else colorRed)
            }
        } else {
            tvPtBase.text = "—"
            tvPtBase.setTextColor(colorSecondary)
        }

        val padStatNames = listOf("A:器用", "B:敏捷", "C:筋力", "D:生命", "E:知力", "F:精神")
        etPadRows.forEachIndexed { idx, refs ->
            val spec = diceSpecs[idx]
            val range = Sw25Calc.validDiceRange(spec)
            val pt = Sw25Calc.calcEtStatPoint(spec, afVals[idx])
            refs.labelView.text = "${padStatNames[idx]} [${range.first}..${range.last}]"
            refs.valView.text = afVals[idx].toString()
            if (pt == null) {
                refs.ptView.text = "(範囲外)"
                refs.ptView.setTextColor(colorAmber)
            } else {
                val sign = if (pt > 0) "+" else ""
                refs.ptView.text = "(${sign}${pt}pt)"
                refs.ptView.setTextColor(if (pt <= 0) colorGreen else colorPrimary)
            }
            refs.growView.text = "成${growVals[idx]}"
        }

        // 3. サブステータス式更新（パッシブ特技・専用装飾品・@補正内訳つき）
        val vitAtStr = if (at.vitResMod != 0) "${if (at.vitResMod > 0) "+" else ""}${at.vitResMod}" else ""
        tvFormulaVitRes.text = "${advLv}+${s.vitB()}$vitAtStr+"
        tvTotalVitRes.text = "= ${s.vitResist()}"

        val extraMndRes = s.raceMndResistBonus() + at.mndResMod
        val extraMndStr = if (extraMndRes != 0) "${if (extraMndRes > 0) "+" else ""}$extraMndRes" else ""
        tvFormulaMndRes.text = "${advLv}+${s.mndB()}$extraMndStr+"
        tvTotalMndRes.text = "= ${s.mndResist()}"

        val extraHp = s.passiveFeatHpBonus() + s.dedicatedAccessoryHpBonus() + at.hpMod
        val extraHpStr = if (extraHp != 0) "${if (extraHp > 0) "+" else ""}$extraHp" else ""
        tvFormulaHp.text = "${advLv * 3}+${s.vit()}$extraHpStr+"
        tvTotalHp.text = "= ${s.maxHp()}"

        if (s.hasNoMp()) {
            tvFormulaMp.text = "なし(マナ不干渉)+"
            tvTotalMp.text = "= 0"
        } else {
            val extraMp = s.raceMpBonus() + s.passiveFeatMpBonus() + s.dedicatedAccessoryMpBonus() + at.mpMod
            val extraMpStr = if (extraMp != 0) "${if (extraMp > 0) "+" else ""}$extraMp" else ""
            tvFormulaMp.text = "${s.magicLvSum() * 3}+${s.mnd()}$extraMpStr+"
            tvTotalMp.text = "= ${s.maxMp()}"
        }

        etExp.setText(fmtNum(s.exp))
        etMoney.setText(fmtNum(s.money))
        tvExpRemainSummary.text = "${fmtNum(remExp)} ／ "
        tvExpRemainSummary.setTextColor(if (remExp < 0) colorRed else colorGreen)
        tvAdvLevelBig.text = advLv.toString()

        val earnedSign = if (s.earnedExp >= 0) "+${fmtNum(s.earnedExp)}" else fmtNum(s.earnedExp)
        val breakdownStr = "初期 ${fmtNum(s.initialExp)} ｜ 報酬 $earnedSign ｜ ピンゾロ自動 +${fmtNum(s.fumbleExp)} (${s.fumbleCount()}回)"
        tvSkillsExpBreakdown.text = "🔒自動集計: $breakdownStr"
        tvAssetsExpSummary.text = "経験点: 残 ${fmtNum(remExp)} 点 ／ 総獲得 ${fmtNum(s.exp)} 点（使用 ${fmtNum(usedExp)} 点）"
        tvAssetsExpSummary.setTextColor(if (remExp < 0) colorRed else colorGreen)
        tvAssetsExpBreakdown.text = "内訳: $breakdownStr"

        // 4. 技能タブ更新（残経験点でレベルアップ可能な技能をリアルタイム強調！）
        val overWarn = if (remExp < 0) " 【経験点超過！】" else ""
        tvSkillsExpHeader.text =
            "冒険者Lv: $advLv  |  使用: ${fmtNum(usedExp)}  |  残EXP: ${fmtNum(remExp)} / ${fmtNum(s.exp)}$overWarn"
        tvSkillsExpHeader.setTextColor(if (remExp < 0) colorRed else colorPrimary)

        var warCount = 0; var warExp = 0
        var magCount = 0; var magExp = 0
        var othCount = 0; var othExp = 0

        CharacterSheet.SKILL_DEFS.forEach { def ->
            val holder = skillRowHolders[def.key] ?: return@forEach
            val lv = s.skillLevel(def.key)
            val cum = if (lv > 0) Sw25Calc.cumulativeExp(def.expTable, lv) else 0
            val nextDiff = Sw25Calc.nextLevelDiffExp(def.expTable, lv)
            val canUpgrade = nextDiff != null && remExp >= nextDiff && def.name !in unselectableSet

            when (def.category) {
                CharacterSheet.CAT_WARRIOR -> { if (lv > 0) warCount++; warExp += cum }
                CharacterSheet.CAT_MAGIC -> { if (lv > 0) magCount++; magExp += cum }
                else -> { if (lv > 0) othCount++; othExp += cum }
            }

            holder.tvRestriction.visibility = if (def.name in unselectableSet) View.VISIBLE else View.GONE
            holder.tvLevel.text = lv.toString()

            if (lv > 0) {
                holder.tvTitle.setTextColor(colorPrimary)
                holder.tvTitle.setTypeface(null, Typeface.BOLD)
                holder.tvLevel.setTextColor(colorGreen)
                val magicExtra = if (def.key in CharacterSheet.MAGIC_SKILL_KEYS) " | 魔力 ${s.magicPower(def.key)}" else ""
                val upBadge = if (canUpgrade) "  ▲Lv.${lv + 1}習得可!" else ""
                val nextStr = if (nextDiff != null) " (次Lv +${fmtNum(nextDiff)})" else " (上限)"
                holder.tvSubInfo.text = "累計 ${fmtNum(cum)}点$nextStr$magicExtra$upBadge"
                holder.tvSubInfo.setTextColor(if (canUpgrade) colorGreen else colorSecondary)
            } else {
                holder.tvTitle.setTextColor(colorSecondary)
                holder.tvTitle.setTypeface(null, Typeface.NORMAL)
                holder.tvLevel.setTextColor(colorSecondary)
                val lv1Cost = if (def.expTable == "A") 1000 else 500
                val upBadge = if (canUpgrade) "  ▲Lv.1習得可!" else ""
                holder.tvSubInfo.text = "Lv1習得: ${fmtNum(lv1Cost)}点$upBadge"
                holder.tvSubInfo.setTextColor(if (canUpgrade) colorGreen else colorSecondary)
            }

            holder.rootView.visibility = if (hideUnlearnedSkills && lv == 0) View.GONE else View.VISIBLE
        }

        tvCatWarriorSummary.text = "習得 $warCount / 6 | ${fmtNum(warExp)}点"
        tvCatMagicSummary.text = "習得 $magCount / 10 | ${fmtNum(magExp)}点"
        tvCatOtherSummary.text = "習得 $othCount / 11 | ${fmtNum(othExp)}点"

        // 5. 特技・自動習得・判定パッケージ・言語ヒント更新
        val autoFeats = s.autoAcquiredFeats()
        if (autoFeats.isEmpty()) {
            tvAutoFeatsBox.text = "自動習得特技なし（グラップラーLv1・スカウトLv5等で自動反映）"
            tvAutoFeatsBox.setTextColor(colorSecondary)
        } else {
            tvAutoFeatsBox.text = autoFeats.joinToString("\n") { (name, src) ->
                val clean = name.removePrefix("《").removeSuffix("》").trim()
                val sum = cachedMasterFeatsByName[clean]?.description?.lineSequence()?.firstOrNull()?.trim().orEmpty()
                val sumSuffix = if (sum.isNotBlank()) " — $sum" else ""
                "★ 《$clean》 ($src)$sumSuffix"
            }
            tvAutoFeatsBox.setTextColor(colorGreen)
        }

        val sagLv = s.skillLevel("lvSag")
        val ridLv = s.skillLevel("lvRid")
        val loreExtra = s.packKnoAdd + at.monsterLoreMod
        val loreExtraNote = if (loreExtra != 0) " (補正${if (loreExtra > 0) "+" else ""}$loreExtra)" else ""
        tvMonsterLoreDetail.text = when {
            sagLv == 0 && ridLv == 0 -> "未習得（平目 2d6・弱点看破不可）$loreExtraNote"
            sagLv >= ridLv -> "セージLv$sagLv + 知力B${s.intB()}$loreExtraNote"
            else -> "ライダーLv$ridLv + 知力B${s.intB()}（※弱点看破は要騎芸）$loreExtraNote"
        }
        tvMonsterLoreBase.text = "${s.monsterKnowledgeBase() + loreExtra} + "
        tvMonsterLoreTotal.text = "= ${s.monsterKnowledge()}"

        val scoLv = s.skillLevel("lvSco")
        val warLv = s.skillLevel("lvWar")
        val initExtra = s.packAgiAdd + at.initiativeMod
        val initExtraNote = if (initExtra != 0) " (補正${if (initExtra > 0) "+" else ""}$initExtra)" else ""
        val cmdRangeSuffix = if (warLv > 0) {
            val (_, m) = s.warleaderCommandRangeMeters()
            " [指揮範囲:半径${m}m]"
        } else ""
        tvInitiativeDetail.text = when {
            scoLv == 0 && warLv == 0 -> "未習得（平目 2d6）$initExtraNote"
            s.isUsingTacticianInitiative() -> "ウォーリーダーLv$warLv + 知力B${s.intB()} + 1【軍師の知略】$initExtraNote$cmdRangeSuffix"
            scoLv >= warLv -> "スカウトLv$scoLv + 敏捷B${s.agiB()}$initExtraNote$cmdRangeSuffix"
            else -> "ウォーリーダーLv$warLv + 敏捷B${s.agiB()}$initExtraNote$cmdRangeSuffix"
        }
        tvInitiativeBase.text = "${s.initiativeBase() + initExtra} + "
        tvInitiativeTotal.text = "= ${s.initiative()}"

        tvLimitMove.text = "${s.limitMove()} m"
        val moveAtNote = if (at.moveMod != 0) "${if (at.moveMod > 0) "+" else ""}${at.moveMod}" else ""
        tvNormalMoveBase.text = "${s.agi()}$moveAtNote+"
        tvNormalMoveTotal.text = "= ${s.moveSpeed()} m"
        tvDashMove.text = "${s.dashMove()} m"

        renderActionPackageTable(s, colorPrimary, colorSecondary, colorBlue)

        val learnedMagics = CharacterSheet.SKILL_DEFS.filter {
            it.key in CharacterSheet.MAGIC_SKILL_KEYS && s.skillLevel(it.key) > 0
        }
        if (learnedMagics.isEmpty()) {
            tvMagicPowerList.text = "習得している魔法技能はありません"
            tvMagicPowerList.setTextColor(colorSecondary)
        } else {
            val extraMag = s.raceMagicPowerBonus() + at.magicPowerMod
            val extraMagNote = if (extraMag != 0) "${if (extraMag > 0) "+" else ""}$extraMag" else ""
            val magLines = learnedMagics.map { def ->
                val lv = s.skillLevel(def.key)
                val fairySuffix = if (def.key == "lvFai") {
                    val (eRank, spRank) = com.example.sw25floating.combat.BasicCombatEngine.fairyContractStaticMaxRanks(lv, s.fairyContractPattern)
                    " ［${s.fairyContractPattern}:属性Rank$eRank${if (spRank > 0) "/カオスRank$spRank" else ""}］"
                } else ""
                "・${def.name} Lv.$lv : 魔力 ${s.magicPower(def.key)} （Lv$lv + 知力B${s.intB()}$extraMagNote）$fairySuffix"
            }.toMutableList()
            val sorLvForDeep = s.skillLevel("lvSor")
            val conLvForDeep = s.skillLevel("lvCon")
            if (sorLvForDeep >= 1 && conLvForDeep >= 1) {
                val deepMaxLv = minOf(sorLvForDeep, conLvForDeep)
                val deepBaseLv = maxOf(sorLvForDeep, conLvForDeep)
                val deepPwr = deepBaseLv + s.intB() + extraMag
                magLines.add("・深智魔法（ウィザード Lv.$deepMaxLv まで行使可） : 魔力 $deepPwr （高Lv$deepBaseLv + 知力B${s.intB()}$extraMagNote）")
            }
            tvMagicPowerList.text = magLines.joinToString("\n") + "\n▶ タップして「魔法」タブで使用可能な魔法一覧を開く"
            tvMagicPowerList.setTextColor(colorPrimary)
            tvMagicPowerList.setOnClickListener { switchTab(TAB_INDEX_MAGIC) }
        }

        // 言語追加習得枠目安（セージ1Lvにつき会話or読文1つ＋バード/アルケミスト等）
        val langBonusCount = sagLv + (if (s.skillLevel("lvBar") >= 1) 1 else 0) +
            (if (s.skillLevel("lvSor") >= 1 || s.skillLevel("lvCon") >= 1 || s.skillLevel("lvWit") >= 1) 1 else 0) +
            (if (s.skillLevel("lvMag") >= 1) 1 else 0)
        val pickedChecks = customLanguages.sumOf { (if (it.speak) 1 else 0) + (if (it.read) 1 else 0) }
        tvLangLearnHint.text = "追加チェック数: $pickedChecks （セージ・魔法系等からの習得目安: 約${langBonusCount}枠）"

        // 6. 装備タブ各カードのインプレース計算結果＋装備ルール適合チェック更新
        weaponItems.forEachIndexed { idx, wItem ->
            val entry = s.weapons.getOrNull(idx) ?: wItem.toEntry()
            val hit = s.calcWeaponHit(entry)
            val effK = s.calcWeaponEffectiveK(entry)
            val effC = s.calcWeaponEffectiveCrit(entry)
            val db = s.calcWeaponDb(entry)
            val dbSign = if (db >= 0) "+$db" else "$db"
            val mw = allMasterWeapons.firstOrNull { it.name == entry.name && it.usage == entry.usage }
                ?: allMasterWeapons.firstOrNull { it.name == entry.name }
            val rankErr = if (entry.name.isNotBlank()) {
                Sw25EquipRules.checkWeaponRankMastery(
                    sheet = s,
                    categoryJa = entry.category,
                    rank = mw?.rank ?: "",
                    isSpecialInstrument = Sw25EquipRules.isSpecialInstrumentWeapon(entry.name, mw?.description ?: "")
                )
            } else null
            val traitErr = when {
                (entry.name == "牙" || mw?.description?.contains("牙が必要") == true) && !Sw25EquipRules.effectiveHasFang(s) ->
                    "身体的特徴［牙］が必要"
                (entry.name == "尻尾" || mw?.description?.contains("尻尾が必要") == true) && !Sw25EquipRules.effectiveHasTail(s) ->
                    "身体的特徴［尻尾］が必要"
                else -> null
            }
            val skillErr = if (entry.name.isNotBlank()) {
                Sw25EquipRules.checkSkillCanUseWeapon(
                    sheet = s,
                    skillKey = entry.skillKey,
                    categoryJa = entry.category,
                    usage = entry.usage,
                    name = entry.name,
                    description = mw?.description ?: "",
                    reqStr = entry.reqStr,
                    rowNote = entry.note
                )
            } else null
            val combinedErr = rankErr ?: traitErr ?: skillErr
            val skDefName = CharacterSheet.SKILL_DEF_MAP[entry.skillKey]?.name ?: "ファイター"
            val skLvNow = s.skillLevel(entry.skillKey)
            val hitSign = if (hit >= 0) "+$hit" else "$hit"

            wItem.tvSkillValue?.text = if (entry.category == "ガン") "射撃+魔動機(Lv.$skLvNow)" else "$skDefName Lv.$skLvNow"
            wItem.tvHitValue?.text = hitSign
            wItem.tvPowerValue?.text = "k$effK @$effC"
            wItem.tvDbValue?.text = dbSign

            wItem.tvLiveSummary?.apply {
                if (combinedErr != null) {
                    text = "⛔ $combinedErr"
                    visibility = View.VISIBLE
                } else {
                    text = ""
                    visibility = View.GONE
                }
            }
        }

        armorComboItems.forEachIndexed { idx, comboItem ->
            val comboEntry = s.armorCombos.getOrNull(idx) ?: comboItem.toEntry((s.armors.size - 1).coerceAtLeast(0))
            val (eva, def) = s.calcArmorComboEvaAndDef(comboEntry)
            comboItem.tvResult?.text = "回避力: $eva  ｜  防護点: $def"
        }

        val firstW = s.weapons.first()
        val (firstEva, firstDef) = s.armorCombos.firstOrNull()?.let { s.calcArmorComboEvaAndDef(it) } ?: (0 to 0)
        val firstHit = s.calcWeaponHit(firstW)
        val firstHitSign = if (firstHit >= 0) "+$firstHit" else "$firstHit"
        val firstDb = s.calcWeaponDb(firstW)
        val firstDbSign = if (firstDb >= 0) "+$firstDb" else "$firstDb"
        val atInfo = if (at.isEmpty()) "" else "\n@常時補正: ${at.toSummaryText()}"
        val firstWLabel = firstW.name.ifBlank { "未装備" }
        val invCount = s.ownedInventory.sumOf { it.quantity }
        tvEquipLivePreview.text =
            "所持金: ${fmtNum(s.money)} G (所持品 ${invCount}点) | 筋力: ${s.str()} | 回避 $firstEva / 防護点 $firstDef\n" +
                "武器1【$firstWLabel】 命中 $firstHitSign / k${s.calcWeaponEffectiveK(firstW)} @${s.calcWeaponEffectiveCrit(firstW)} db$firstDbSign$atInfo"

        refreshModernTogglePillsUi()
        renderModernEquipKpiDashboard(s, firstW, firstHitSign, firstDbSign, firstEva, firstDef, invCount, at)

        val ruleProfile = Sw25EquipRules.buildActiveRuleProfileSummary(s)
        val auditIssues = Sw25EquipRules.auditCharacterEquipment(s, allMasterWeapons, allMasterArmors)
        if (auditIssues.isEmpty()) {
            tvEquipRuleAudit.text = "✓ 装備ルール適合 ［$ruleProfile］"
            tvEquipRuleAudit.setTextColor(colorGreen)
        } else {
            val hasBlocking = auditIssues.any { it.startsWith("⛔") }
            val hasWarn = auditIssues.any { it.startsWith("⚠") }
            tvEquipRuleAudit.text = "［$ruleProfile］\n" + auditIssues.joinToString("\n")
            tvEquipRuleAudit.setTextColor(
                when {
                    hasBlocking -> colorRed
                    hasWarn -> colorAmber
                    else -> colorBlue
                }
            )
        }

        // 7. 名誉点サマリ更新
        val usedHonor = s.usedHonorPoints()
        val remHonor = s.remainingHonorPoints()
        val rankCost = Sw25Calc.rankCost(s.adventurerRank) + Sw25Calc.barbarosRankCost(s.barbarosRank)
        tvHonorSummary.text =
            "残名誉点: ${fmtNum(remHonor)} / 総獲得: ${fmtNum(s.honor)} （消費計: ${fmtNum(usedHonor)}点 [ランク$rankCost]）"
        tvHonorSummary.setTextColor(if (remHonor < 0) colorRed else colorGreen)
    }

    private fun renderModernEquipKpiDashboard(
        s: CharacterSheet,
        firstW: WeaponEntry,
        firstHitSign: String,
        firstDbSign: String,
        firstEva: Int,
        firstDef: Int,
        invCount: Int,
        at: GlobalAtModifiers
    ) {
        containerEquipKpiDashboard.removeAllViews()

        val kpiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun makeKpiTile(label: String, mainVal: String, subVal: String, accentHex: String, marginEndDp: Int): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = makeModernCardBg("#162032", "#334155", 10, 1)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(marginEndDp)
                }
                addView(TextView(this@CharacterActivity).apply {
                    text = label
                    textSize = 9.5f
                    isSingleLine = true
                    setTextColor(Color.parseColor("#94A3B8"))
                })
                addView(TextView(this@CharacterActivity).apply {
                    text = mainVal
                    textSize = 15.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(accentHex))
                    setPadding(0, dp(1), 0, 0)
                })
                addView(TextView(this@CharacterActivity).apply {
                    text = subVal
                    textSize = 9f
                    isSingleLine = true
                    setTextColor(Color.parseColor("#CBD5E1"))
                })
            }

        val fencerCap = (s.str() + 1) / 2
        kpiRow.addView(makeKpiTile("💰 所持金", "${fmtNum(s.money)} G", "所持品 ${invCount}点", "#FCD34D", 5))
        kpiRow.addView(makeKpiTile("💪 筋力(必筋)", "${s.str()}", "軽戦士上限 $fencerCap", "#E2E8F0", 5))
        kpiRow.addView(makeKpiTile("⚡ 回避力", "$firstEva", "敏捷B +${s.agiB()}", "#38BDF8", 5))
        kpiRow.addView(makeKpiTile("🛡 防護点", "$firstDef", "種族/習熟込", "#34D399", 0))
        containerEquipKpiDashboard.addView(kpiRow)

        val summaryBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#0F172A", "#1E293B", 9, 1)
            setPadding(dp(9), dp(6), dp(9), dp(6))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        val firstWLabel = firstW.name.ifBlank { "未装備" }
        summaryBar.addView(TextView(this).apply {
            text = "⚔ メイン武器【$firstWLabel】  命中 $firstHitSign  ｜  威力 k${s.calcWeaponEffectiveK(firstW)} @${s.calcWeaponEffectiveCrit(firstW)}  ｜  追加D $firstDbSign"
            textSize = 11.2f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
        })
        if (!at.isEmpty()) {
            summaryBar.addView(TextView(this).apply {
                text = "✦ 常時補正(@): ${at.toSummaryText()}"
                textSize = 10.2f
                setTextColor(Color.parseColor("#6EE7B7"))
                setPadding(0, dp(2), 0, 0)
            })
        }
        containerEquipKpiDashboard.addView(summaryBar)
    }

    private fun renderActionPackageTable(
        s: CharacterSheet,
        colorPrimary: Int,
        colorSecondary: Int,
        colorBlue: Int
    ) {
        containerPackageRows.removeAllViews()

        fun makeCell(txt: String, weight: Float, color: Int, bold: Boolean = false, center: Boolean = true): TextView =
            TextView(this).apply {
                text = txt
                textSize = 11f
                setTextColor(color)
                if (bold) setTypeface(null, Typeface.BOLD)
                gravity = if (center) Gravity.CENTER else Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
            }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        header.addView(makeCell("技能 (Lv)", 1.3f, colorSecondary, bold = true, center = false))
        header.addView(makeCell("技巧", 0.85f, colorSecondary, bold = true))
        header.addView(makeCell("運動", 0.85f, colorSecondary, bold = true))
        header.addView(makeCell("観察", 0.85f, colorSecondary, bold = true))
        header.addView(makeCell("知識", 0.85f, colorSecondary, bold = true))
        containerPackageRows.addView(header)

        data class PackRow(val label: String, val lv: Int, val tec: String, val agi: String, val obs: String, val kno: String)
        val rows = mutableListOf<PackRow>()

        val sco = s.skillLevel("lvSco")
        rows.add(
            PackRow(
                "スカウト ($sco)", sco,
                if (sco > 0) "${sco + s.dexB() + s.packTecAdd}" else "—",
                if (sco > 0) "${sco + s.agiB() + s.packAgiAdd}" else "—",
                if (sco > 0) "${sco + s.intB() + s.packObsAdd}" else "—",
                "—"
            )
        )

        val ran = s.skillLevel("lvRan")
        rows.add(
            PackRow(
                "レンジャー ($ran)", ran,
                if (ran > 0) "${ran + s.dexB() + s.packTecAdd}" else "—",
                if (ran > 0) "${ran + s.agiB() + s.packAgiAdd}" else "—",
                if (ran > 0) "${ran + s.intB() + s.packObsAdd}*" else "—",
                "—"
            )
        )

        val sag = s.skillLevel("lvSag")
        rows.add(
            PackRow(
                "セージ ($sag)", sag,
                "—",
                "—",
                if (sag > 0) "${sag + s.intB() + s.packObsAdd}*" else "—",
                if (sag > 0) "${sag + s.intB() + s.packKnoAdd}" else "—"
            )
        )

        val rid = s.skillLevel("lvRid")
        if (rid > 0) {
            rows.add(
                PackRow(
                    "ライダー ($rid)", rid,
                    "${rid + s.dexB() + s.packTecAdd}*",
                    "${rid + s.agiB() + s.packAgiAdd}*",
                    "${rid + s.intB() + s.packObsAdd}*",
                    "${rid + s.intB() + s.packKnoAdd}*"
                )
            )
        }

        val alc = s.skillLevel("lvAlc")
        if (alc > 0) rows.add(PackRow("アルケミスト ($alc)", alc, "—", "—", "—", "${alc + s.intB() + s.packKnoAdd}*"))

        val geo = s.skillLevel("lvGeo")
        if (geo > 0) rows.add(PackRow("ジオマンサー ($geo)", geo, "—", "—", "${geo + s.intB() + s.packObsAdd}*", "—"))

        val bar = s.skillLevel("lvBar")
        if (bar > 0) rows.add(PackRow("バード ($bar)", bar, "—", "—", "—", "${bar + s.intB() + s.packKnoAdd}*"))

        val war = s.skillLevel("lvWar")
        if (war > 0) {
            val warInit = if (s.hasTacticianInitiative()) maxOf(war + s.agiB(), war + s.intB() + 1) + s.packAgiAdd else war + s.agiB() + s.packAgiAdd
            rows.add(PackRow("ウォーリーダー ($war)", war, "—", "${warInit}*", "—", "—"))
        }

        rows.forEach { r ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(6), dp(5), dp(6), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }
            val active = r.lv > 0
            line.addView(makeCell(r.label, 1.3f, if (active) colorPrimary else colorSecondary, bold = active, center = false))
            line.addView(makeCell(r.tec, 0.85f, if (r.tec != "—") colorBlue else colorSecondary, bold = r.tec != "—"))
            line.addView(makeCell(r.agi, 0.85f, if (r.agi != "—") colorBlue else colorSecondary, bold = r.agi != "—"))
            line.addView(makeCell(r.obs, 0.85f, if (r.obs != "—") colorBlue else colorSecondary, bold = r.obs != "—"))
            line.addView(makeCell(r.kno, 0.85f, if (r.kno != "—") colorBlue else colorSecondary, bold = r.kno != "—"))
            containerPackageRows.addView(line)
        }

        val noteBuilder = StringBuilder("※ *印は特定条件（自然環境・薬品学・地図作製・受け身・見識等）のみ対応")
        if (s.race.contains("タビット")) {
            noteBuilder.append("\n※ タビット種族特徴［第六感］: 危険感知判定 = ${s.adventurerLevel() + s.intB()} (冒険者Lv+知力B)")
        }
        containerPackageRows.addView(TextView(this).apply {
            text = noteBuilder.toString()
            textSize = 9.5f
            setTextColor(colorSecondary)
            setPadding(dp(2), dp(4), dp(2), 0)
        })
    }

    // =========================================================================
    // 経験点・所持金の厳密操作ダイアログ ＆ アコーディオン増減履歴ログ描画
    // =========================================================================
    private fun updateAssetLogAccordionTitle() {
        val arrow = if (isAssetLogExpanded) "▼" else "▶"
        val verb = if (isAssetLogExpanded) "を隠す" else "を表示"
        btnToggleAssetLog.text = "$arrow 📜 所持金・経験点の増減ログ$verb（全 ${assetLogList.size} 件）"
    }

    private fun renderAssetLogsSection() {
        updateAssetLogAccordionTitle()
        containerAssetLogs.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (assetLogList.isEmpty()) {
            containerAssetLogs.addView(TextView(this).apply {
                text = "まだ増減ログはありません（戦闘でのピンゾロ自動反映・ショップ売買・経験点獲得・所持金入出金を行うと自動的に記録されます）"
                textSize = 10.5f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            })
            return
        }

        assetLogList.take(80).forEach { entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(dp(8), dp(5), dp(8), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }

            val topLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topLine.addView(TextView(this).apply {
                text = "[${entry.timestamp}] ${entry.source}"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (entry.source.startsWith("自動")) colorBlue else colorAmber)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            val deltaParts = mutableListOf<String>()
            if (entry.expDelta != 0) {
                val sign = if (entry.expDelta > 0) "+" else ""
                deltaParts.add("EXP ${sign}${fmtNum(entry.expDelta)} (計${fmtNum(entry.expAfter)})")
            }
            if (entry.moneyDelta != 0) {
                val sign = if (entry.moneyDelta > 0) "+" else ""
                deltaParts.add("${sign}${fmtNum(entry.moneyDelta)}G (残${fmtNum(entry.moneyAfter)}G)")
            }
            val deltaPositive = entry.expDelta > 0 || (entry.expDelta == 0 && entry.moneyDelta >= 0)
            topLine.addView(TextView(this).apply {
                text = deltaParts.joinToString(" / ")
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (deltaPositive) colorGreen else colorRed)
            })
            card.addView(topLine)

            if (entry.reason.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = entry.reason
                    textSize = 11f
                    setTextColor(colorPrimary)
                    setPadding(0, dp(2), 0, 0)
                })
            }
            containerAssetLogs.addView(card)
        }
    }

    /**
     * ユーザー側で経験点を獲得（または誤入力訂正）して即座に技能成長へ反映＆ログ保存するダイアログ
     */
    private fun showGainExpDialog() {
        val snap = buildSheetFromUi()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)

        var isSubtractCorrection = false

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        root.addView(TextView(this).apply {
            text = "🔒 現在: 総獲得 ${fmtNum(snap.exp)} 点 ／ 使用 ${fmtNum(snap.usedExp())} 点 ／ 残EXP ${fmtNum(snap.remainingExp())} 点\n" +
                "（初期 ${fmtNum(initialExpState)} + 報酬 ${fmtNum(earnedExpState)} + ピンゾロ自動 ${fmtNum(fumbleExpState)}）"
            textSize = 11f
            setTextColor(colorSecondary)
        })

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val btnModeAdd = TextView(this).apply {
            text = "＋ 経験点を獲得"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
        }
        val btnModeSub = TextView(this).apply {
            text = "－ 誤入力の減算訂正"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        modeRow.addView(btnModeAdd)
        modeRow.addView(btnModeSub)
        root.addView(modeRow)

        val etAmount = EditText(this).apply {
            hint = "経験点数（例: 1000）"
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(6) }
        }

        // ワンタップ入力チップ（+500 / +1000 / +1500 / +2000）
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        listOf(500, 1000, 1500, 2000).forEach { preset ->
            quickRow.addView(TextView(this).apply {
                text = "+${fmtNum(preset)}"
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorBlue)
                setBackgroundResource(R.drawable.bg_stepper_btn)
                setPadding(dp(6), dp(5), dp(6), dp(5))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
                setOnClickListener {
                    val cur = etAmount.text.toString().trim().toIntOrNull() ?: 0
                    etAmount.setText((cur + preset).toString())
                }
            })
        }
        root.addView(quickRow)
        root.addView(etAmount)

        val etReason = EditText(this).apply {
            hint = "理由メモ（例: セッション報酬・依頼達成）"
            setText("セッション獲得経験点")
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(6) }
        }
        root.addView(etReason)

        fun refreshModeButtons() {
            val inactiveBg = ContextCompat.getColor(this, R.color.surface_input)
            val redBg = ContextCompat.getColor(this, R.color.accent_red)
            btnModeAdd.setBackgroundColor(if (!isSubtractCorrection) colorBlue else inactiveBg)
            btnModeAdd.setTextColor(if (!isSubtractCorrection) android.graphics.Color.WHITE else colorSecondary)
            btnModeSub.setBackgroundColor(if (isSubtractCorrection) redBg else inactiveBg)
            btnModeSub.setTextColor(if (isSubtractCorrection) android.graphics.Color.WHITE else colorSecondary)
            if (isSubtractCorrection && etReason.text.toString() == "セッション獲得経験点") {
                etReason.setText("経験点の誤入力訂正")
            } else if (!isSubtractCorrection && etReason.text.toString() == "経験点の誤入力訂正") {
                etReason.setText("セッション獲得経験点")
            }
        }
        btnModeAdd.setOnClickListener { isSubtractCorrection = false; refreshModeButtons() }
        btnModeSub.setOnClickListener { isSubtractCorrection = true; refreshModeButtons() }
        refreshModeButtons()

        AlertDialog.Builder(this)
            .setTitle("✨ 経験点の獲得・記録")
            .setView(root)
            .setPositiveButton("反映して保存") { _, _ ->
                val rawAmt = etAmount.text.toString().trim().toIntOrNull() ?: 0
                if (rawAmt <= 0) {
                    Toast.makeText(this, "1点以上の経験点を入力してください", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val signed = if (isSubtractCorrection) -rawAmt else rawAmt
                val newEarned = earnedExpState + signed
                val newTotal = initialExpState + newEarned + fumbleExpState
                if (newTotal < snap.usedExp()) {
                    Toast.makeText(
                        this,
                        "現在習得中の技能使用経験点（${fmtNum(snap.usedExp())}点）を下回るため減算できません。先に技能レベルを下げてください。",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setPositiveButton
                }
                earnedExpState = newEarned
                val reason = etReason.text.toString().trim().ifBlank {
                    if (isSubtractCorrection) "経験点減算訂正" else "セッション獲得経験点"
                }
                assetLogList.add(
                    0,
                    AssetLogEntry(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = if (isSubtractCorrection) "手動/経験点訂正" else "手動/経験点獲得",
                        expDelta = signed,
                        expAfter = newTotal,
                        moneyDelta = 0,
                        moneyAfter = moneyState,
                        reason = reason
                    )
                )
                renderAssetLogsSection()
                saveCurrentCharacter(silent = true)
                val newRem = buildSheetFromUi().remainingExp()
                Toast.makeText(
                    this,
                    "経験点 ${if (signed > 0) "+" else ""}${fmtNum(signed)} 点を反映しました！（残EXP: ${fmtNum(newRem)}点 — 技能タブでLvアップ可能です）",
                    Toast.LENGTH_LONG
                ).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * ユーザー側で所持金の収入（報酬・戦利品換金）または支出（宿代・生活費など）を記録・保存するダイアログ
     */
    private fun showAdjustMoneyDialog() {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)

        var isExpense = false

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        root.addView(TextView(this).apply {
            text = "🔒 現在所持金: ${fmtNum(moneyState)} G\n（装備・アイテムの購入／売却はショップ画面から自動的に連動・記録されます）"
            textSize = 11f
            setTextColor(colorSecondary)
        })

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val btnIncome = TextView(this).apply {
            text = "＋ 収入（報酬・換金）"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
        }
        val btnSpend = TextView(this).apply {
            text = "－ 支出（宿代・経費）"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        modeRow.addView(btnIncome)
        modeRow.addView(btnSpend)
        root.addView(modeRow)

        val etAmount = EditText(this).apply {
            hint = "金額 (G)（例: 500）"
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(6) }
        }

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        listOf(100, 500, 1000, 2000).forEach { preset ->
            quickRow.addView(TextView(this).apply {
                text = "+${fmtNum(preset)}G"
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorGreen)
                setBackgroundResource(R.drawable.bg_stepper_btn)
                setPadding(dp(6), dp(5), dp(6), dp(5))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
                setOnClickListener {
                    val cur = etAmount.text.toString().trim().toIntOrNull() ?: 0
                    etAmount.setText((cur + preset).toString())
                }
            })
        }
        root.addView(quickRow)
        root.addView(etAmount)

        val etReason = EditText(this).apply {
            hint = "理由メモ（例: 依頼報酬・宿屋代）"
            setText("依頼報酬・戦利品換金")
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(6) }
        }
        root.addView(etReason)

        fun refreshModeButtons() {
            val inactiveBg = ContextCompat.getColor(this, R.color.surface_input)
            btnIncome.setBackgroundColor(if (!isExpense) android.graphics.Color.parseColor("#16A34A") else inactiveBg)
            btnIncome.setTextColor(if (!isExpense) android.graphics.Color.WHITE else colorSecondary)
            btnSpend.setBackgroundColor(if (isExpense) colorAmber else inactiveBg)
            btnSpend.setTextColor(if (isExpense) android.graphics.Color.parseColor("#14171F") else colorSecondary)
            if (isExpense && etReason.text.toString() == "依頼報酬・戦利品換金") {
                etReason.setText("宿代・生活費などの支出")
            } else if (!isExpense && etReason.text.toString() == "宿代・生活費などの支出") {
                etReason.setText("依頼報酬・戦利品換金")
            }
        }
        btnIncome.setOnClickListener { isExpense = false; refreshModeButtons() }
        btnSpend.setOnClickListener { isExpense = true; refreshModeButtons() }
        refreshModeButtons()

        AlertDialog.Builder(this)
            .setTitle("💰 所持金の入出金・記録")
            .setView(root)
            .setPositiveButton("反映して保存") { _, _ ->
                val rawAmt = etAmount.text.toString().trim().toIntOrNull() ?: 0
                if (rawAmt <= 0) {
                    Toast.makeText(this, "1G以上の金額を入力してください", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val signed = if (isExpense) -rawAmt else rawAmt
                val newMoney = moneyState + signed
                if (newMoney < 0) {
                    Toast.makeText(this, "所持金が不足しています（現在: ${fmtNum(moneyState)} G）", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                moneyState = newMoney
                val totalExp = initialExpState + earnedExpState + fumbleExpState
                val reason = etReason.text.toString().trim().ifBlank {
                    if (isExpense) "所持金支出" else "所持金収入"
                }
                assetLogList.add(
                    0,
                    AssetLogEntry(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = if (isExpense) "手動/所持金支出" else "手動/所持金収入",
                        expDelta = 0,
                        expAfter = totalExp,
                        moneyDelta = signed,
                        moneyAfter = newMoney,
                        reason = reason
                    )
                )
                renderAssetLogsSection()
                saveCurrentCharacter(silent = true)
                Toast.makeText(
                    this,
                    "所持金 ${if (signed > 0) "+" else ""}${fmtNum(signed)} G を記録しました（現在所持金: ${fmtNum(newMoney)} G）",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * 高レベル作成時などの「初期レギュレーション（初期経験点・初期所持金）」専用設定ダイアログ
     * （通常のプレイ中報酬獲得とは明確に分離し、変更履歴もログへ記録）
     */
    private fun showInitialRegulationDialog() {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)

        val presets = listOf(
            Triple("初期作成（3,000 EXP / 1,200 G）", 3000, 1200),
            Triple("Lv3〜4作成（7,000 EXP / 2,400 G）", 7000, 2400),
            Triple("Lv5〜6作成（13,000 EXP / 6,000 G）", 13000, 6000),
            Triple("Lv7〜8作成（23,000 EXP / 14,000 G）", 23000, 14000),
            Triple("Lv9〜10作成（40,000 EXP / 30,000 G）", 40000, 30000)
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        root.addView(TextView(this).apply {
            text = "※キャラクター作成時の初期経験点レギュレーションを変更します（セッションで得た経験点は「＋経験点を獲得」を使用してください）。"
            textSize = 10.5f
            setTextColor(colorSecondary)
        })

        val etInitExp = EditText(this).apply {
            setText(initialExpState.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(colorPrimary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        val cbResetMoneyToReg = CheckBox(this).apply {
            text = "所持金も選択プリセットの初期所持金に合わせる"
            textSize = 11f
            setTextColor(colorSecondary)
            isChecked = false
        }
        var selectedPresetGold = moneyState

        val spPresets = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@CharacterActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("プリセットから選択...") + presets.map { it.first }
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (pos > 0) {
                        val p = presets[pos - 1]
                        etInitExp.setText(p.second.toString())
                        selectedPresetGold = p.third
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        root.addView(spPresets)
        root.addView(TextView(this).apply { text = "初期経験点 (EXP)"; textSize = 10.5f; setTextColor(colorSecondary); setPadding(0, dp(6), 0, dp(2)) })
        root.addView(etInitExp)
        root.addView(cbResetMoneyToReg)

        AlertDialog.Builder(this)
            .setTitle("⚙ 初期作成レギュレーション変更")
            .setView(root)
            .setPositiveButton("変更して記録") { _, _ ->
                val newInitExp = etInitExp.text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: initialExpState
                val expDiff = newInitExp - initialExpState
                val newMoney = if (cbResetMoneyToReg.isChecked) selectedPresetGold else moneyState
                val moneyDiff = newMoney - moneyState
                if (expDiff == 0 && moneyDiff == 0) return@setPositiveButton

                initialExpState = newInitExp
                moneyState = newMoney
                val newTotal = initialExpState + earnedExpState + fumbleExpState
                assetLogList.add(
                    0,
                    AssetLogEntry(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "設定/初期レギュ",
                        expDelta = expDiff,
                        expAfter = newTotal,
                        moneyDelta = moneyDiff,
                        moneyAfter = moneyState,
                        reason = "初期レギュレーション設定（初期EXP:${fmtNum(newInitExp)}）"
                    )
                )
                renderAssetLogsSection()
                saveCurrentCharacter(silent = true)
                Toast.makeText(this, "初期レギュレーションを更新しました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // アーケインレリック完全対応：種族・希少種ピッカー／生まれ表／アビスカース3回振り／種族変身切替
    // =========================================================================
    private fun updateOpbProfileSummaryUi(s: CharacterSheet) {
        if (!::tvOpbProfileSummaryCard.isInitialized) return
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        if (s.swordGraceEnabled) {
            btnRestoreSwordGrace.visibility = View.VISIBLE
            if (s.swordGraceAvailable) {
                btnRestoreSwordGrace.text = "✨恩寵:可"
                btnRestoreSwordGrace.setTextColor(colorGreen)
            } else {
                btnRestoreSwordGrace.text = "🗣恩寵回復"
                btnRestoreSwordGrace.setTextColor(colorAmber)
            }
        } else {
            btnRestoreSwordGrace.visibility = View.GONE
        }

        if (!s.hasOpbProfile() && !s.isVagrant) {
            tvOpbProfileSummaryCard.text = "OPBプロファイル未設定（「📜 OPB経歴・パーソナリティ・剣の恩寵」または「★ おまかせ一括ビルド」から設定可能）"
            tvOpbProfileSummaryCard.setTextColor(colorSecondary)
        } else {
            val leftName = resolveLeftNeighborNameInParty(s.id)
            tvOpbProfileSummaryCard.text = s.opbCompactCardSummary(leftName)
            tvOpbProfileSummaryCard.setTextColor(
                if (s.opbProvenanceNote.contains("Gemini")) colorAmber else colorPrimary
            )
        }
    }

    private fun updateArcaneRelicRaceCardUi(s: CharacterSheet, variant: ArcaneRelicRaceCatalog.PlayableRaceVariant?) {
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        val isAbyssborne = s.race.contains("アビスボーン") || s.raceAbility.contains("奈落の落とし子")
        btnOpenAbyssCursePicker.visibility = if (isAbyssborne) View.VISIBLE else View.GONE

        // 変身・開眼トグルボタン（スプリガン／リカント系／アビスアイ）
        val formConfig: Pair<String, String>? = when {
            s.race.contains("スプリガン") || s.raceAbility.contains("巨人化") ->
                "[巨人化ON]" to "🔥［巨人化］(敏-6/筋+12/生+12)"
            s.race.contains("大型草食獣") || s.raceAbility.contains("大型草食獣") ->
                "[獣変貌:大型草食獣ON]" to "🐾［獣変貌:大型草食獣］(HP+10)"
            s.race.contains("小型草食獣") || s.raceAbility.contains("小型草食獣") ->
                "[獣変貌:小型草食獣ON]" to "🐾［獣変貌:小型草食獣］(敏B+1)"
            s.race.contains("リカント") || s.raceAbility.contains("獣変貌") ->
                "[獣変貌:通常ON]" to "🐾［獣変貌］(筋B+2)"
            (s.race.contains("アビスアイ") || s.raceAbility.contains("アビスアイ")) && s.adventurerLevel() < 11 ->
                "[アビスアイ開眼ON]" to "👁［アビスアイ開眼］(命中+${if (s.adventurerLevel() >= 6) 2 else 1})"
            else -> null
        }

        if (formConfig == null) {
            btnToggleRacialForm.visibility = View.GONE
        } else {
            btnToggleRacialForm.visibility = View.VISIBLE
            val (token, label) = formConfig
            val active = s.statusEffectNote.contains(token)
            btnToggleRacialForm.text = if (active) "$label: ON" else "$label: OFF"
            btnToggleRacialForm.setTextColor(if (active) colorGreen else colorAmber)
        }

        if (variant == null) {
            tvArRaceSummaryCard.text = "現在の種族: ${s.race.ifBlank { "未設定" }} ｜ 「🧬 種族・希少種を選択」から全45種（希少種・新種族含む）を選べます"
            return
        }

        val modStr = variant.statModSummary().let { if (it.isNotEmpty()) " ｜ 能力修正: $it" else "" }
        val unsel = variant.unselectableSkillNames().let {
            if (it.isNotEmpty()) " ｜ 🚫習得不可: ${it.joinToString("・")}" else ""
        }
        val weakStr = if (variant.weaknessText.isNotBlank()) "\n⚠ 弱点: ${variant.weaknessText}" else ""
        val lvEnhance = when {
            s.adventurerLevel() >= 11 -> "\n★Lv11強化適用中: ${variant.lv11Enhancement}"
            s.adventurerLevel() >= 6 -> "\n★Lv6強化適用中: ${variant.lv6Enhancement}"
            else -> "\nLv6強化: ${variant.lv6Enhancement}"
        }
        tvArRaceSummaryCard.text =
            "【${variant.sourceTag}】${variant.displayName}（穢れ:${variant.taint} / 寿命:${variant.lifespan}）\n" +
                "ダイス: ${variant.diceFormulaSummary()}$modStr$unsel\n" +
                "特徴: ${variant.traitBracketSummary}$weakStr$lvEnhance"
    }

    private fun toggleRacialFormState() {
        val raceText = etRace.text.toString()
        val abilText = etRaceAbility.text.toString()
        val token = when {
            raceText.contains("スプリガン") || abilText.contains("巨人化") -> "[巨人化ON]"
            raceText.contains("大型草食獣") || abilText.contains("大型草食獣") -> "[獣変貌:大型草食獣ON]"
            raceText.contains("小型草食獣") || abilText.contains("小型草食獣") -> "[獣変貌:小型草食獣ON]"
            raceText.contains("リカント") || abilText.contains("獣変貌") -> "[獣変貌:通常ON]"
            raceText.contains("アビスアイ") || abilText.contains("アビスアイ") -> "[アビスアイ開眼ON]"
            else -> return
        }
        val cur = etStatusEffects.text.toString()
        val next = if (cur.contains(token)) {
            cur.replace(token, "").trim()
        } else {
            if (cur.isBlank()) token else "$cur $token"
        }
        etStatusEffects.setText(next)
        setDirty(true)
        recalculateAll()
    }

    private fun ensureVariantSpecialEquipment(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant) {
        if (variant.parentRaceId == "leprechaun" && !accessoryItems.any { it.slot == "他" && it.isSubSlot }) {
            accessoryItems.add(MutableAccessory(slot = "他", isSubSlot = true))
            renderAccessoriesSection()
        }
        if (variant.id == "weakling_tannoz") {
            val featsJoined = featSlotValues.values.joinToString(" ")
            val (targetClawName, targetClawK) = when {
                featsJoined.contains("武器習熟S/格闘") || featsJoined.contains("武器の達人") -> "甲殻烈爪" to 20
                featsJoined.contains("武器習熟A/格闘") -> "甲殻鋭爪" to 15
                else -> "甲殻爪" to 10
            }
            val existingIdx = weaponItems.indexOfFirst { it.name.startsWith("甲殻") }
            if (existingIdx < 0) {
                val bestSk = listOf("lvGra", "lvFig", "lvBat", "lvFen")
                    .firstOrNull { (skillLevels[it] ?: 0) > 0 } ?: "lvGra"
                weaponItems.add(
                    0,
                    MutableWeapon(
                        name = targetClawName,
                        usage = "1H拳",
                        reqStr = 0,
                        hitMod = 1,
                        k = targetClawK,
                        critical = 10,
                        category = "格闘",
                        skillKey = bestSk,
                        note = "[甲殻の手]"
                    )
                )
                renderWeaponsSection()
            } else if (weaponItems[existingIdx].name != targetClawName || weaponItems[existingIdx].k != targetClawK) {
                weaponItems[existingIdx].name = targetClawName
                weaponItems[existingIdx].k = targetClawK
                renderWeaponsSection()
            }
        }
        cbPhysFang.isChecked = variant.parentRaceId == "lycanthrope"
        cbPhysTail.isChecked = variant.parentRaceId == "lildraken" && variant.id != "hairy_lildraken"
    }

    private fun applyRaceVariantToFields(
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        applyBaseStats: Boolean,
        rollDice: Boolean
    ) {
        val parentIdx = races.indexOfFirst { it.id == variant.parentRaceId }.coerceAtLeast(0)
        isBindingUi = true
        try {
            spRacePicker.setSelection(parentIdx)
            etRace.setText(variant.displayName)
            etRaceAbility.setText(variant.traitBracketSummary)
            etSin.setText(variant.taint.toString())
            // 種族固有の能力値修正（パイカ種・リパス種・ウィークリング4出自）を能力値補正欄へ自動セット
            etAddA.setText(variant.statModA.toString())
            etAddB.setText(variant.statModB.toString())
            etAddC.setText(variant.statModC.toString())
            etAddD.setText(variant.statModD.toString())
            etAddE.setText(variant.statModE.toString())
            etAddF.setText(variant.statModF.toString())

            if (applyBaseStats) {
                etTec.setText(variant.baseTec.toString())
                etPhy.setText(variant.basePhy.toString())
                etSpi.setText(variant.baseSpi.toString())
            }
            if (rollDice) {
                etA.setText(rollDiceExpr(variant.diceA).toString())
                etB.setText(rollDiceExpr(variant.diceB).toString())
                etC.setText(rollDiceExpr(variant.diceC).toString())
                etD.setText(rollDiceExpr(variant.diceD).toString())
                etE.setText(rollDiceExpr(variant.diceE).toString())
                etF.setText(rollDiceExpr(variant.diceF).toString())
            }
            // 選択不可技能が既に習得されていた場合は0へリセットして警告
            variant.unselectableSkillKeys.forEach { sk ->
                if ((skillLevels[sk] ?: 0) > 0) {
                    skillLevels[sk] = 0
                }
            }
            // 以前の種族変身トークンをクリア
            val cleanedStatus = etStatusEffects.text.toString()
                .replace("[巨人化ON]", "")
                .replace("[獣変貌:通常ON]", "")
                .replace("[獣変貌:大型草食獣ON]", "")
                .replace("[獣変貌:小型草食獣ON]", "")
                .replace("[アビスアイ開眼ON]", "")
                .trim()
            etStatusEffects.setText(cleanedStatus)
        } finally {
            isBindingUi = false
        }
        ensureVariantSpecialEquipment(variant)
        setDirty(true)
        renderFeatAndArtSlotsSection()
        renderRaceLanguagesSection()
        recalculateAll()
    }

    private fun showArcaneRelicRacePickerDialog() {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        var activeGroup = ArcaneRelicRaceCatalog.RaceGroup.ALL
        var searchQuery = ""
        lateinit var dialog: AlertDialog

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
        }

        // 1. カテゴリタブバー
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipScroll.addView(chipRow)
        root.addView(chipScroll)

        // 2. 検索バー
        val etSearch = EditText(this).apply {
            hint = "🔍 種族名・希少種・種族特徴・適性ロールで検索..."
            textSize = 12f
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6); bottomMargin = dp(6) }
        }
        root.addView(etSearch)

        // 3. 種族カード一覧
        val listScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(430)
            )
        }
        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listScroll.addView(listContainer)
        root.addView(listScroll)

        val currentVarId = currentMatchedVariant()?.id ?: ""

        fun renderList() {
            chipRow.removeAllViews()
            ArcaneRelicRaceCatalog.RaceGroup.values().forEach { grp ->
                val cnt = ArcaneRelicRaceCatalog.variantsForFilter(grp, "").size
                val selected = grp == activeGroup
                val chip = TextView(this).apply {
                    text = "${grp.label}($cnt)"
                    textSize = 11f
                    setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(if (selected) Color.WHITE else colorSecondary)
                    setBackgroundResource(if (selected) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
                    if (selected) setBackgroundColor(colorBlue)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(5) }
                    setOnClickListener {
                        activeGroup = grp
                        renderList()
                    }
                }
                chipRow.addView(chip)
            }

            listContainer.removeAllViews()
            val items = ArcaneRelicRaceCatalog.variantsForFilter(activeGroup, searchQuery)
            if (items.isEmpty()) {
                listContainer.addView(TextView(this).apply {
                    text = "該当する種族・希少種がありません"
                    textSize = 12f
                    setTextColor(colorSecondary)
                    setPadding(dp(8), dp(16), dp(8), dp(16))
                })
                return
            }

            items.forEach { v ->
                val isCur = v.id == currentVarId
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_stat_cell)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    setOnClickListener {
                        dialog.dismiss()
                        showRaceVariantConfirmDialog(v)
                    }
                }

                // ヘッダー行：種族名 ＋ 出典タグ ＋ 穢れ
                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val curMark = if (isCur) "★選択中 " else ""
                header.addView(TextView(this).apply {
                    text = "$curMark${v.displayName}"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (isCur) colorGreen else colorPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                val badgeColor = when {
                    v.isRareSpecies -> colorAmber
                    v.categoryGroup == ArcaneRelicRaceCatalog.RaceGroup.AR_NEW -> colorBlue
                    v.categoryGroup == ArcaneRelicRaceCatalog.RaceGroup.OPB -> colorGreen
                    else -> colorSecondary
                }
                header.addView(TextView(this).apply {
                    val taintTag = if (v.taint > 0) " / 穢れ${v.taint}" else ""
                    text = "[${v.sourceTag}$taintTag]"
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(badgeColor)
                })
                card.addView(header)

                // ダイス＆能力値変更＆習得不可技能
                val diceLine = buildString {
                    append("標準基礎 技${v.baseTec}/体${v.basePhy}/心${v.baseSpi} ｜ ${v.diceFormulaSummary()}")
                    val mod = v.statModSummary()
                    if (mod.isNotEmpty()) append("\n✨能力値変更: $mod")
                }
                card.addView(TextView(this).apply {
                    text = diceLine
                    textSize = 10.5f
                    setTextColor(if (v.statModSummary().isNotEmpty()) colorGreen else colorSecondary)
                    setPadding(0, dp(2), 0, 0)
                })

                if (v.unselectableSkillKeys.isNotEmpty()) {
                    card.addView(TextView(this).apply {
                        text = "🚫 選択不可技能: ${v.unselectableSkillNames().joinToString("・")}"
                        textSize = 10.5f
                        setTextColor(colorRed)
                        setPadding(0, dp(1), 0, 0)
                    })
                }

                // 特徴＆おすすめロール
                card.addView(TextView(this).apply {
                    text = "${v.traitBracketSummary}\n💡 ${v.roleHint}"
                    textSize = 11f
                    setTextColor(colorPrimary)
                    setPadding(0, dp(3), 0, 0)
                })

                listContainer.addView(card)
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                renderList()
            }
        })

        renderList()

        dialog = AlertDialog.Builder(this)
            .setTitle("🧬 種族・希少種を選択（アーケインレリック準拠）")
            .setView(root)
            .setNegativeButton("閉じる", null)
            .create()
        dialog.show()
    }

    private fun showRaceVariantConfirmDialog(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant) {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)

        val detailText = buildString {
            append("区分: ${variant.sourceTag}  ｜  親種族: ${variant.parentRaceName}  ｜  穢れ: ${variant.taint}  ｜  寿命: ${variant.lifespan}\n")
            append("能力ダイス: ${variant.diceFormulaSummary()}\n")
            val mod = variant.statModSummary()
            if (mod.isNotEmpty()) append("能力値の変更: $mod（最低1）\n")
            val unsel = variant.unselectableSkillNames()
            if (unsel.isNotEmpty()) append("選択不可の技能: ${unsel.joinToString("、")}\n")
            if (variant.weaknessText.isNotBlank()) append("弱点: ${variant.weaknessText}\n")
            append("\n【種族特徴】\n")
            variant.traitDetails.forEach { (tName, tDesc) ->
                append("■ [$tName]\n$tDesc\n")
            }
            append("\n【レベル強化】\n")
            append("・6レベル: ${variant.lv6Enhancement}\n")
            append("・11レベル: ${variant.lv11Enhancement}")
        }

        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(8))
        }
        box.addView(TextView(this).apply {
            text = detailText
            textSize = 11.5f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(colorPrimary)
        })
        scroll.addView(box)

        val builder = AlertDialog.Builder(this)
            .setTitle("🧬 ${variant.displayName}")
            .setView(scroll)
            .setPositiveButton("✨ 反映して「生まれ表」へ進む") { _, _ ->
                applyRaceVariantToFields(variant, applyBaseStats = true, rollDice = false)
                if (variant.parentRaceId == "abyssborne") {
                    showAbyssCursePickerDialog(onFinished = { showBirthTablePickerDialog(variant) })
                } else {
                    showBirthTablePickerDialog(variant)
                }
            }
            .setNeutralButton("種族特徴のみ反映") { _, _ ->
                applyRaceVariantToFields(variant, applyBaseStats = false, rollDice = false)
                Toast.makeText(this, "「${variant.displayName}」の特徴・能力値変更を反映しました", Toast.LENGTH_SHORT).show()
                if (variant.parentRaceId == "abyssborne") {
                    showAbyssCursePickerDialog()
                }
            }
            .setNegativeButton("戻る") { _, _ ->
                showArcaneRelicRacePickerDialog()
            }
        builder.show()
    }

    private fun showBirthTablePickerDialog(explicitVariant: ArcaneRelicRaceCatalog.PlayableRaceVariant? = null) {
        val variant = explicitVariant ?: currentMatchedVariant() ?: ArcaneRelicRaceCatalog.ALL_VARIANTS.first()
        val births = ArcaneRelicRaceCatalog.birthsForParentRace(variant.parentRaceId)
        if (births.isEmpty()) {
            Toast.makeText(this, "該当種族の生まれ表がありません", Toast.LENGTH_SHORT).show()
            return
        }

        val options = mutableListOf("🎲 ランダムに生まれを決定（ダイス自動振り）")
        options.addAll(births.map { "[${it.rollLabel}] ${it.summaryLabel()}" })

        StyledChoiceDialog.Builder(this)
            .setTitle("🎲 ${variant.displayName} の生まれ表を選択")
            .setItems(options.toTypedArray()) { _, which ->
                val chosen = if (which == 0) births.random() else births[which - 1]
                applyBirthSelection(variant, chosen)
            }
            .setNegativeButton("スキップ / 閉じる", null)
            .show()
    }

    private fun applyBirthSelection(
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        birth: ArcaneRelicRaceCatalog.RaceBirthEntry
    ) {
        // 選択不可技能と生まれ初期所有技能の衝突チェック（例：フロウライトのエンハンサー不可等）
        val candidateSkillGroups = ArcaneRelicRaceCatalog.skillKeysFromSpec(birth.initialSkillsSpec)
            .map { group -> group.filter { it !in variant.unselectableSkillKeys } }
            .filter { it.isNotEmpty() }

        fun commitWithSkills(chosenSkills: List<String>, alsoRollAf: Boolean) {
            isBindingUi = true
            try {
                etBirth.setText(birth.birthName)
                etTec.setText(birth.tec.toString())
                etPhy.setText(birth.phy.toString())
                etSpi.setText(birth.spi.toString())
                if (chosenSkills.isNotEmpty()) {
                    // 新規作成中（全技能Lv0または初期作成状態）なら初期所有技能Lv1を自動セット
                    val currentMaxLv = skillLevels.values.maxOrNull() ?: 0
                    if (currentMaxLv <= 2) {
                        skillLevels.keys.toList().forEach { skillLevels[it] = 0 }
                        chosenSkills.forEach { sk -> skillLevels[sk] = 1 }
                    } else {
                        chosenSkills.forEach { sk ->
                            if ((skillLevels[sk] ?: 0) == 0) skillLevels[sk] = 1
                        }
                    }
                }
                if (alsoRollAf) {
                    etA.setText(rollDiceExpr(variant.diceA).toString())
                    etB.setText(rollDiceExpr(variant.diceB).toString())
                    etC.setText(rollDiceExpr(variant.diceC).toString())
                    etD.setText(rollDiceExpr(variant.diceD).toString())
                    etE.setText(rollDiceExpr(variant.diceE).toString())
                    etF.setText(rollDiceExpr(variant.diceF).toString())
                }
            } finally {
                isBindingUi = false
            }
            setDirty(true)
            renderFeatAndArtSlotsSection()
            recalculateAll()
            val skLabel = chosenSkills.mapNotNull { CharacterSheet.SKILL_DEF_MAP[it]?.name }.joinToString("＆")
            val skMsg = if (skLabel.isNotEmpty()) "（初期技能: ${skLabel}Lv1）" else ""
            Toast.makeText(
                this,
                "生まれ「${birth.birthName}」(技${birth.tec}/体${birth.phy}/心${birth.spi})を反映しました$skMsg",
                Toast.LENGTH_LONG
            ).show()
        }

        fun promptRollMode(chosenSkills: List<String>) {
            StyledChoiceDialog.Builder(this)
                .setTitle("能力値（A〜F）の決定方法")
                .setItems(
                    arrayOf(
                        "🎲 ダイスでA〜Fを今すぐ自動振りする",
                        "📊 ETポイント割り振り初期値（平均値）をセット",
                        "現在のA〜F数値をそのまま維持"
                    )
                ) { _, modeIdx ->
                    when (modeIdx) {
                        0 -> commitWithSkills(chosenSkills, alsoRollAf = true)
                        1 -> {
                            commitWithSkills(chosenSkills, alsoRollAf = false)
                            val masterRace = currentMatchedMasterRace()
                            val initVals = Sw25Calc.defaultEtInitialValues(masterRace)
                            val afInputs = listOf(etA, etB, etC, etD, etE, etF)
                            initVals.forEachIndexed { i, v -> afInputs[i].setText(v.toString()) }
                            layoutEtPad.visibility = View.VISIBLE
                            recalculateAll()
                        }
                        else -> commitWithSkills(chosenSkills, alsoRollAf = false)
                    }
                }
                .show()
        }

        if (candidateSkillGroups.size >= 2) {
            // アビスボーン「傭兵（ファイターorグラップラー）」「魔法使い（ソーサラーorコンジャラー）」対応
            val labels = candidateSkillGroups.map { grp ->
                grp.mapNotNull { CharacterSheet.SKILL_DEF_MAP[it]?.name }.joinToString("＆") + " Lv.1"
            }.toTypedArray()
            StyledChoiceDialog.Builder(this)
                .setTitle("「${birth.birthName}」の初期所有技能を選択")
                .setItems(labels) { _, idx -> promptRollMode(candidateSkillGroups[idx]) }
                .show()
        } else {
            promptRollMode(candidateSkillGroups.firstOrNull() ?: emptyList())
        }
    }

    private fun showAbyssCursePickerDialog(onFinished: (() -> Unit)? = null) {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)

        var rolledThree = ArcaneRelicRaceCatalog.rollThreeAbyssCurses()
        var showAll36 = false
        lateinit var dialog: AlertDialog

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        root.addView(TextView(this).apply {
            text = "アビスボーン公式作成ルール（AR p.8 / p.44）：\n「アビスカース表」を無作為に3回振り、その中から1つを選んで採用します（※奈落の魔域内では無効）。"
            textSize = 11f
            setTextColor(colorSecondary)
        })

        val btnBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6); bottomMargin = dp(6) }
        }
        val btnReroll3 = Button(this).apply {
            text = "🎲 3回振り直す"
            textSize = 11f
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(colorBlue)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(4) }
        }
        val btnToggleAll = Button(this).apply {
            text = "全36種一覧を表示"
            textSize = 11f
            setTextColor(colorAmber)
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this@CharacterActivity, R.color.surface_input)
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
        }
        btnBar.addView(btnReroll3)
        btnBar.addView(btnToggleAll)
        root.addView(btnBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360))
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listBox)
        root.addView(scroll)

        fun applyCurse(entry: ArcaneRelicRaceCatalog.AbyssCurseEntry) {
            val cleanedAbility = etRaceAbility.text.toString()
                .replace(Regex("""［アビスカース\([^］]+］(\([^)]+\))?(\s*@\S+)?"""), "")
                .trim()
            val newAbility = if (cleanedAbility.isEmpty()) entry.formattedTraitTag()
            else "$cleanedAbility ${entry.formattedTraitTag()}"
            etRaceAbility.setText(newAbility)

            if (entry.autoAtMod.isNotBlank() && !etStatusEffects.text.toString().contains(entry.autoAtMod)) {
                val curSt = etStatusEffects.text.toString().trim()
                etStatusEffects.setText(if (curSt.isEmpty()) entry.autoAtMod else "$curSt ${entry.autoAtMod}")
            }
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "アビスカース ${entry.code}${entry.title} を採用しました", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            onFinished?.invoke()
        }

        fun renderCurses() {
            listBox.removeAllViews()
            btnToggleAll.text = if (showAll36) "🎲 3回振り候補に戻す" else "全36種一覧を表示"
            val targetList = if (showAll36) ArcaneRelicRaceCatalog.ABYSS_CURSES else rolledThree
            targetList.forEachIndexed { idx, c ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_stat_cell)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    setOnClickListener { applyCurse(c) }
                }
                val prefix = if (!showAll36) "候補#${idx + 1}  " else ""
                val atBadge = if (c.autoAtMod.isNotBlank()) "  [${c.autoAtMod} 自動反映]" else ""
                card.addView(TextView(this).apply {
                    text = "$prefix[${c.code}] ${c.title} （${c.timing}）$atBadge"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorAmber)
                })
                card.addView(TextView(this).apply {
                    text = c.effect
                    textSize = 11.5f
                    setTextColor(colorPrimary)
                    setPadding(0, dp(3), 0, 0)
                })
                listBox.addView(card)
            }
        }

        btnReroll3.setOnClickListener {
            showAll36 = false
            rolledThree = ArcaneRelicRaceCatalog.rollThreeAbyssCurses()
            renderCurses()
        }
        btnToggleAll.setOnClickListener {
            showAll36 = !showAll36
            renderCurses()
        }

        renderCurses()

        dialog = AlertDialog.Builder(this)
            .setTitle("🔮 アビスカース選択（アビスボーン）")
            .setView(root)
            .setNegativeButton("後で選ぶ") { _, _ -> onFinished?.invoke() }
            .create()
        dialog.show()
    }

    // =========================================================================
    // Tab 6: 騎獣（ライダー）・クリエイトゴーレム（コンジャラー）・使い魔・フェロー出力 UI
    // =========================================================================
    private fun renderCompanionsPanelUi(s: CharacterSheet) {
        if (!::containerCompanionsDynamic.isInitialized) return
        containerCompanionsDynamic.removeAllViews()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        fun makeCard(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        fun makeBtn(label: String, textCol: Int, bgCol: Int, weight: Float = 1f, marginEndDp: Int = 4, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 11f
                isSingleLine = true
                setTextColor(textCol)
                backgroundTintList = android.content.res.ColorStateList.valueOf(bgCol)
                minWidth = 0
                minHeight = 0
                setPadding(dp(6), 0, dp(6), 0)
                layoutParams = LinearLayout.LayoutParams(0, dp(34), weight).apply { marginEnd = dp(marginEndDp) }
                setOnClickListener { onClick() }
            }
        }

        // ---------------------------------------------------------------------
        // 1. 🐎 騎獣（ライダー技能）カード
        // ---------------------------------------------------------------------
        val mountCard = makeCard()
        val ridLv = s.skillLevel("lvRid")
        val rideArts = s.effectiveLearnedArts("騎芸")
        mountCard.addView(TextView(this).apply {
            text = "🐎 騎獣・騎乗管理（ライダー技能 Lv.$ridLv）"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
        })
        mountCard.addView(TextView(this).apply {
            val artsLabel = if (rideArts.isEmpty()) "未習得" else rideArts.joinToString("・")
            text = "所持金: ${fmtNum(s.money)}G ｜ 習得騎芸(${rideArts.size}): $artsLabel"
            textSize = 11f
            setTextColor(colorSecondary)
            setPadding(0, dp(2), 0, dp(6))
        })

        val activeMount = cachedMasterMounts.firstOrNull { it.id == mountConfigState.mountId }
        if (mountConfigState.enabled && activeMount != null) {
            val computed = MountRuleCalculator.compute(s, activeMount, mountConfigState, rideArts)
            val statusBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            val contractLabel = if (mountConfigState.contractType == "owned") "所有(永続)" else "レンタル契約"
            val deployLabel = if (mountConfigState.defaultMounted) "戦闘開始時:騎乗" else "戦闘開始時:下馬同行"
            val eligColor = if (computed.isEligibleLevel) colorGreen else colorRed
            val eligText = if (computed.isEligibleLevel) "実効Lv.${computed.effectiveLevel} (適正Lv.${activeMount.levelRange})"
            else "⚠適正不足(要ライダーLv.${activeMount.minLevel} / 現在Lv.$ridLv)"

            statusBox.addView(TextView(this).apply {
                text = "★ 契約中: ${computed.displayName} ［${computed.categoryJa} / $contractLabel / $deployLabel］"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorGreen)
            })
            statusBox.addView(TextView(this).apply {
                text = "$eligText ｜ 移動:${computed.moveText} ｜ 生抵:${computed.vitResBase}(${computed.vitResBase + 7}) 精抵:${computed.mndResBase}(${computed.mndResBase + 7})"
                textSize = 11f
                setTextColor(eligColor)
                setPadding(0, dp(2), 0, dp(4))
            })

            val partsLines = computed.parts.joinToString("\n") { p ->
                val cNote = if (p.critMod < 0) " C${10 + p.critMod}" else ""
                "・[${p.partName}] ${p.attackMethod}: 命中${p.hitBase}(${p.hitBase + 7}) / 打撃2d+${p.dmgBonus}$cNote / 回避${p.evaBase}(${p.evaBase + 7}) / 防護${p.defPoint} / HP${p.maxHp} MP${p.maxMp}"
            }
            val equipLines = buildList {
                if (mountConfigState.armorItemName.isNotBlank()) add("鎧:${mountConfigState.armorItemName}")
                if (mountConfigState.addonItemNames.isNotEmpty()) add("追加装備:${mountConfigState.addonItemNames.joinToString("・")}")
            }.joinToString(" ／ ").ifBlank { "騎獣装備: なし" }
            val specLines = computed.specials.filter { !it.name.contains("信頼") }.joinToString("\n") { sp ->
                val badge = if (sp.unlocked) "✅" else "🔒(${sp.unlockNote})"
                "$badge ${sp.name}: ${sp.description.take(48)}"
            }
            statusBox.addView(TextView(this).apply {
                val extraSp = if (specLines.isNotBlank()) "\n$specLines" else ""
                text = "$partsLines\n$equipLines$extraSp"
                textSize = 11f
                setTextColor(colorPrimary)
            })
            mountCard.addView(statusBox)

            val mRow1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            }
            mRow1.addView(makeBtn("🐎 騎獣変更", Color.WHITE, colorBlue, 1.1f) { showMountSelectionDialog(s) })
            mRow1.addView(makeBtn("🛡 騎獣装備", colorAmber, colorSurface, 1.05f) { showMountEquipmentDialog(s) })
            mRow1.addView(makeBtn(if (mountConfigState.defaultMounted) "開始:騎乗" else "開始:下馬", colorPrimary, colorSurface, 0.95f) {
                mountConfigState = mountConfigState.copy(defaultMounted = !mountConfigState.defaultMounted)
                setDirty(true)
                recalculateAll()
            })
            mRow1.addView(makeBtn("愛馬名", colorPrimary, colorSurface, 0.75f, 0) { showRenameCompanionDialog("騎獣の愛称", mountConfigState.customName, activeMount.name) { newName ->
                mountConfigState = mountConfigState.copy(customName = newName)
                setDirty(true)
                recalculateAll()
            } })
            mountCard.addView(mRow1)

            val mRow2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
            }
            mRow2.addView(makeBtn("🛒 騎獣・装備ショップ", Color.WHITE, colorGreen, 1.4f) { openShopForCurrentCharacter("mount") })
            mRow2.addView(makeBtn("同行解除", colorRed, colorSurface, 0.8f, 0) {
                mountConfigState = mountConfigState.copy(enabled = false)
                setDirty(true)
                recalculateAll()
            })
            mountCard.addView(mRow2)
        } else {
            mountCard.addView(TextView(this).apply {
                text = "現在契約・同行中の騎獣はありません（全30種の動物・魔動機・幻獣からレンタルまたは購入して同行できます）。"
                textSize = 11.5f
                setTextColor(colorSecondary)
                setPadding(0, 0, 0, dp(6))
            })
            val mRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            mRow.addView(makeBtn("🐎 騎獣を契約・選択（全30種）", Color.WHITE, colorBlue, 1.3f) { showMountSelectionDialog(s) })
            mRow.addView(makeBtn("🛒 騎獣・装備ショップ", Color.WHITE, colorGreen, 1.0f, 0) { openShopForCurrentCharacter("mount") })
            mountCard.addView(mRow)
        }
        containerCompanionsDynamic.addView(mountCard)

        // ---------------------------------------------------------------------
        // 2. 🗿 クリエイト・ゴーレム（コンジャラー技能）＆使い魔カード
        // ---------------------------------------------------------------------
        val golemCard = makeCard()
        val conLv = s.skillLevel("lvCon")
        val sorLv = s.skillLevel("lvSor")
        golemCard.addView(TextView(this).apply {
            text = "🗿 クリエイト・ゴーレム＆使い魔（操霊 Lv.$conLv / 真語 Lv.$sorLv）"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
        })
        val spellBadges = buildList {
            add(if (conLv >= 3) "✅【クリエイト・ゴーレム】(Lv${conLv}以下作成可)" else "🔒【クリエイト・ゴーレム】(要コンジャラーLv3)")
            if (conLv >= 5) add("✅【インテンス・コントロール】(命回+2/D+2/被D-2)")
            if (conLv >= 3 && sorLv >= 3) add("✅深智【インスタント・ゴーレム】(戦闘中召喚可)")
        }.joinToString(" ｜ ")
        golemCard.addView(TextView(this).apply {
            text = spellBadges
            textSize = 10.5f
            setTextColor(if (conLv >= 3) colorGreen else colorSecondary)
            setPadding(0, dp(2), 0, dp(6))
        })

        val activeGolem = cachedMasterGolems.firstOrNull { it.id == golemConfigState.golemMonsterId }
        if (golemConfigState.enabled && activeGolem != null) {
            val computedG = GolemRuleCatalog.compute(s, activeGolem, golemConfigState)
            val gBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            val matQuality = if (golemConfigState.useSuperiorMaterial) "上級素材(強化枠 ${computedG.validEnhancements.size}/${computedG.maxSlots})" else "基本素材(強化枠 0)"
            gBox.addView(TextView(this).apply {
                text = "★ 使役中: ${computedG.displayName} ［Lv.${activeGolem.level} ゴーレム(${computedG.info.sizeTier}) / $matQuality］"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (computedG.isEligibleLevel) colorAmber else colorRed)
            })
            if (!computedG.isEligibleLevel) {
                gBox.addView(TextView(this).apply {
                    text = "⚠ 作成にはコンジャラーLv.${activeGolem.level.coerceAtLeast(3)}以上が必要です（現在Lv.$conLv）"
                    textSize = 10.5f
                    setTextColor(colorRed)
                })
            }
            val gPartsText = computedG.parts.joinToString("\n") { p ->
                "・[${p.partName}] ${p.attackMethod}: 命中${p.hitBase}(${p.hitBase + 7}) / 打撃2d+${p.dmgBonus} / 回避${p.evaBase}(${p.evaBase + 7}) / 防護${p.defPoint} / HP${p.maxHp}"
            }
            val enhText = if (computedG.validEnhancements.isEmpty()) "強化アイテム: 未装着"
            else "強化アイテム: " + computedG.validEnhancements.joinToString("、") { "${it.itemName}[${it.summary}]" }
            gBox.addView(TextView(this).apply {
                text = "生抵:${computedG.vitResBase}(${computedG.vitResBase + 7}) 精抵:${computedG.mndResBase}(${computedG.mndResBase + 7}) ｜ ○毒・病気・精神効果無効\n$gPartsText\n$enhText"
                textSize = 11f
                setTextColor(colorPrimary)
                setPadding(0, dp(3), 0, 0)
            })
            golemCard.addView(gBox)

            val gRow1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            }
            gRow1.addView(makeBtn("🗿 機体変更", Color.WHITE, colorBlue, 1f) { showGolemSelectionDialog(s) })
            gRow1.addView(makeBtn("💎 強化アイテム(${computedG.validEnhancements.size}/${computedG.maxSlots})", colorAmber, colorSurface, 1.35f) {
                showGolemEnhanceDialog(s, computedG)
            })
            gRow1.addView(makeBtn("名称", colorPrimary, colorSurface, 0.65f) {
                showRenameCompanionDialog("ゴーレムの愛称", golemConfigState.customName, activeGolem.name) { newName ->
                    golemConfigState = golemConfigState.copy(customName = newName)
                    setDirty(true)
                    recalculateAll()
                }
            })
            gRow1.addView(makeBtn("解除", colorRed, colorSurface, 0.65f, 0) {
                golemConfigState = golemConfigState.copy(enabled = false)
                setDirty(true)
                recalculateAll()
            })
            golemCard.addView(gRow1)
            val gRowShop = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
            }
            gRowShop.addView(makeBtn("🛒 素材・強化ショップを開く", Color.WHITE, colorGreen, 1f, 0) {
                openShopForCurrentCharacter("golem_material", "ゴーレム素材・強化品")
            })
            golemCard.addView(gRowShop)
        } else {
            golemCard.addView(TextView(this).apply {
                text = "現在作成・同行中のゴーレムはありません（オークLv2〜ドラコ・プラチニジウムLv13の全16種と強化アイテムに対応）。"
                textSize = 11.5f
                setTextColor(colorSecondary)
                setPadding(0, 0, 0, dp(6))
            })
            val gRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            gRow.addView(makeBtn("🗿 ゴーレムを作成・選択（全16種）", Color.WHITE, colorBlue, 1.35f) { showGolemSelectionDialog(s) })
            gRow.addView(makeBtn("🛒 素材ショップ", Color.WHITE, colorGreen, 0.85f, 0) { openShopForCurrentCharacter("golem_material", "ゴーレム素材・強化品") })
            golemCard.addView(gRow)
        }

        // 使い魔（ファミリア）サブバー
        val famRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val famStatusText = if (familiarConfigState.enabled && familiarConfigState.familiarMonsterId.isNotBlank()) {
            val tierStr = if (familiarConfigState.isTier2) "ファミリアⅡ" else "ファミリア"
            "🐈 契約使い魔: $tierStr・${familiarConfigState.animalKind}（共用MP+${familiarConfigState.sharedMpPool} 適用中）"
        } else {
            "🐈 使い魔（真語Lv4【ファミリア】/ Lv11【ファミリアⅡ】）: 未契約"
        }
        famRow.addView(TextView(this).apply {
            text = famStatusText
            textSize = 11f
            setTextColor(if (familiarConfigState.enabled) colorGreen else colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        famRow.addView(makeBtn(if (familiarConfigState.enabled) "使い魔変更/解除" else "＋使い魔契約", colorBlue, colorSurface, 0.65f, 0) {
            showFamiliarPickerDialog(s)
        })
        golemCard.addView(famRow)

        // デーモンルーラー「“扉の小魔”＆封入具」設定バー（ML p.29-30, 47）
        val impRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val impStatusText = if (doorImpConfigState.enabled) {
            val vSpec = doorImpConfigState.vesselSpec()
            val modSummary = listOfNotNull(
                vSpec.castMod.takeIf { it != 0 }?.let { "行使${if (it > 0) "+${it}" else "${it}"}" },
                vSpec.returnMod.takeIf { it != 0 }?.let { "送還+${it}" },
                vSpec.demonAchieveMod.takeIf { it != 0 }?.let { "魔神達成+${it}" }
            ).joinToString("・").ifBlank { "修正なし" }
            "${doorImpConfigState.summaryLine()}\n（出会い:${doorImpConfigState.encounter} ／ 封入具効果:${modSummary}）"
        } else {
            "😈 “扉の小魔”（デーモンルーラー専用・外見/性格/封入具6種）: 未契約"
        }
        impRow.addView(TextView(this).apply {
            text = impStatusText
            textSize = 11f
            setTextColor(if (doorImpConfigState.enabled) colorAmber else colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        impRow.addView(makeBtn(if (doorImpConfigState.enabled) "小魔設定/解除" else "＋扉の小魔", colorAmber, colorSurface, 0.65f, 0) {
            showDoorImpConfigDialog(s)
        })
        golemCard.addView(impRow)

        // メイガスアーツ p.77 操霊魔法【クリエイト・アンデッド】（全9種）同行設定バー
        val undeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val activeUndeadSpec = if (undeadConfigState.enabled && undeadConfigState.undeadMonsterId.isNotBlank()) {
            UndeadRuleCatalog.specFor(undeadConfigState.undeadMonsterId)
        } else null
        val undeadStatusText = if (activeUndeadSpec != null) {
            val uName = undeadConfigState.customName.ifBlank { activeUndeadSpec.undeadName }
            "💀 使役アンデッド: $uName ［魔物Lv.${activeUndeadSpec.monsterLv} / 要操霊Lv.${activeUndeadSpec.reqConjurerLv}・MP${activeUndeadSpec.mpCost}］"
        } else {
            "💀 【クリエイト・アンデッド】（MA p.77 全9種：スケルトンLv3〜ロトンビーストLv13）: 未使役"
        }
        undeadRow.addView(TextView(this).apply {
            text = undeadStatusText
            textSize = 11f
            setTextColor(if (activeUndeadSpec != null) colorAmber else colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        undeadRow.addView(makeBtn(if (activeUndeadSpec != null) "アンデッド変更/解除" else "＋アンデッド作成", colorBlue, colorSurface, 0.72f, 0) {
            showUndeadSelectionDialog(s)
        })
        golemCard.addView(undeadRow)

        // メイガスアーツ p.160-161 バード用ペット（小鳥・蛙・虫）管理バー
        val barLv = s.skillLevel("lvBar")
        val maxPets = BardPetRuleCatalog.maxPetSlots(barLv)
        val effPets = s.effectiveBardPets()
        val petRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val petStatusText = if (effPets.isNotEmpty()) {
            "🐦 バード用ペット(${effPets.size}/${maxPets}匹): ${effPets.joinToString("・")}（1日3曲・最大3分継続歌唱＆楽素減衰防止）"
        } else {
            "🐦 バード用ペット（MA p.160 小鳥/蛙/虫・バードLv3:1匹/Lv5:2匹/Lv7:3匹）: ${if (maxPets > 0) "未編成(最大${maxPets}匹)" else "要バードLv3"}"
        }
        petRow.addView(TextView(this).apply {
            text = petStatusText
            textSize = 11f
            setTextColor(if (effPets.isNotEmpty()) colorGreen else colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        petRow.addView(makeBtn(if (effPets.isNotEmpty()) "ペット変更" else "＋ペット購入/編成", colorGreen, colorSurface, 0.72f, 0) {
            showBardPetManagerDialog(s)
        })
        golemCard.addView(petRow)
        containerCompanionsDynamic.addView(golemCard)

        // ---------------------------------------------------------------------
        // 3. 🤝 フェロー（1d6行動表NPC）出力・登録カード
        // ---------------------------------------------------------------------
        val fellowCard = makeCard()
        val previewFellow = FellowGenerator.fromCharacterSheet(s)
        fellowCard.addView(TextView(this).apply {
            text = "🤝 このキャラクターの「フェロー行動表（1d6）」"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
        })
        fellowCard.addView(TextView(this).apply {
            text = "現在の能力値・装備・習得魔法・特技から公式ルール（想定出目7/8/9/10）の1d6フェロー表を自動生成します。フェローとして登録するとパーティ同行枠や基本戦闘で1d6行動できます。"
            textSize = 10.5f
            setTextColor(colorSecondary)
            setPadding(0, dp(2), 0, dp(6))
        })
        fellowCard.addView(TextView(this).apply {
            text = previewFellow.compactTablePreview()
            textSize = 11f
            setTextColor(colorPrimary)
            setBackgroundResource(R.drawable.bg_stat_cell)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        })

        val fRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        }
        fRow.addView(makeBtn("🤝 パーティの同行フェローに登録", Color.WHITE, colorGreen, 1.45f) {
            val existing = FellowRepository.loadAll(this).firstOrNull { it.sourceCharId == s.id }
            val toSave = if (existing != null) previewFellow.copy(id = existing.id) else previewFellow
            FellowRepository.upsert(this, toSave)
            Toast.makeText(this, "「${toSave.name}」を同行フェローに登録しました（初期画面・戦闘画面で使用可能）", Toast.LENGTH_LONG).show()
        })
        fRow.addView(makeBtn("🎲 1d6試振", colorAmber, colorSurface, 0.75f, 0) {
            val d6 = kotlin.random.Random.nextInt(1, 7)
            val row = previewFellow.rowFor1d6(d6)
            val msg = row.options.mapIndexed { idx, opt ->
                "候補${idx + 1}: ${opt.title}\n  ${opt.dialogue}\n  効果: ${opt.summaryText()}（消費:${opt.costNote}）"
            }.joinToString("\n\n")
            AlertDialog.Builder(this)
                .setTitle("🎲 フェロー1d6ロール結果: 出目【$d6】（${row.rollRange}欄）")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show()
        })
        fellowCard.addView(fRow)
        containerCompanionsDynamic.addView(fellowCard)
    }

    private fun showUndeadSelectionDialog(s: CharacterSheet) {
        val conLv = s.skillLevel("lvCon")
        val options = mutableListOf<Pair<String, () -> Unit>>()
        if (undeadConfigState.enabled) {
            options.add("❌ アンデッドの同行・使役を解除する" to {
                undeadConfigState = CharacterUndeadConfig()
                setDirty(true)
                recalculateAll()
                Toast.makeText(this, "アンデッドの使役を解除しました", Toast.LENGTH_SHORT).show()
            })
            val curSpec = UndeadRuleCatalog.specFor(undeadConfigState.undeadMonsterId)
            if (curSpec != null) {
                options.add("✏️ 使役中のアンデッドの名前を変更（現在: ${undeadConfigState.customName.ifBlank { curSpec.undeadName }}）" to {
                    showRenameCompanionDialog("使役アンデッドの呼称", undeadConfigState.customName, curSpec.undeadName) { newName ->
                        undeadConfigState = undeadConfigState.copy(customName = newName)
                        setDirty(true)
                        recalculateAll()
                    }
                })
            }
        }
        for (sp in UndeadRuleCatalog.UNDEAD_SPECS) {
            val ok = conLv >= sp.reqConjurerLv
            val mark = if (ok) "✅" else "🔒"
            val itemNote = if (sp.optionalItemName != null) " / 触媒:${sp.optionalItemName}(${sp.optionalItemPrice}G)" else ""
            options.add("$mark 【${sp.undeadName}】(魔物Lv.${sp.monsterLv}) 要操霊Lv.${sp.reqConjurerLv}・MP${sp.mpCost}\n  素体:${sp.materialDesc}$itemNote" to {
                if (sp.optionalItemName != null && sp.optionalItemPrice > 0) {
                    val modes = arrayOf(
                        "戦場の死体から無償で作製する（0G）",
                        "〈${sp.optionalItemName}〉（${fmtNum(sp.optionalItemPrice)}G）を購入・消費して作製する"
                    )
                    StyledChoiceDialog.Builder(this)
                        .setTitle("💀 【${sp.undeadName}】作製方法を選択（MA p.77）")
                        .setItems(modes) { _, mIdx ->
                            if (mIdx == 1) {
                                if (moneyState < sp.optionalItemPrice) {
                                    Toast.makeText(this, "所持金が不足しています（必要:${sp.optionalItemPrice}G）", Toast.LENGTH_LONG).show()
                                    return@setItems
                                }
                                moneyState -= sp.optionalItemPrice
                                etMoney.setText(fmtNum(moneyState))
                                assetLogList.add(
                                    0,
                                    AssetLogEntry(
                                        timestamp = CharacterRepository.nowTimestamp(),
                                        source = "自動/アンデッド作成",
                                        expDelta = 0,
                                        expAfter = initialExpState + earnedExpState + fumbleExpState,
                                        moneyDelta = -sp.optionalItemPrice,
                                        moneyAfter = moneyState,
                                        reason = "【クリエイト・アンデッド】${sp.undeadName}（${sp.optionalItemName}購入消費）"
                                    )
                                )
                                renderAssetLogsSection()
                            }
                            undeadConfigState = CharacterUndeadConfig(
                                enabled = true,
                                undeadMonsterId = sp.monsterId,
                                customName = sp.undeadName,
                                usedSubstituteItem = (mIdx == 1)
                            )
                            setDirty(true)
                            recalculateAll()
                            Toast.makeText(this, "💀 アンデッド「${sp.undeadName}」を使役・同行設定しました", Toast.LENGTH_SHORT).show()
                        }
                        .show()
                } else {
                    undeadConfigState = CharacterUndeadConfig(
                        enabled = true,
                        undeadMonsterId = sp.monsterId,
                        customName = sp.undeadName,
                        usedSubstituteItem = false
                    )
                    setDirty(true)
                    recalculateAll()
                    Toast.makeText(this, "💀 アンデッド「${sp.undeadName}」を使役・同行設定しました", Toast.LENGTH_SHORT).show()
                }
            })
        }
        StyledChoiceDialog.Builder(this)
            .setTitle("💀 【クリエイト・アンデッド】全9種（操霊Lv.$conLv / MA p.77）")
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                options[which].second.invoke()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showBardPetManagerDialog(s: CharacterSheet) {
        val barLv = s.skillLevel("lvBar")
        val maxPets = BardPetRuleCatalog.maxPetSlots(barLv)
        if (maxPets <= 0) {
            Toast.makeText(this, "バード用ペットを所持するにはバード技能Lv3以上が必要です（Lv3:1匹 / Lv5:2匹 / Lv7:3匹：MA p.160）", Toast.LENGTH_LONG).show()
            return
        }
        val selectedSet = s.effectiveBardPets().toMutableSet()
        val petSpecs = listOf(
            Triple("小鳥", "🐦 小鳥（100G）", "アーリーバード・モラル・レジスタンス・クラップ等を継続歌唱"),
            Triple("蛙", "🐸 蛙（100G）", "アンビエント・バラード・ブレイク・ダル等を継続歌唱"),
            Triple("虫", "🦗 虫（100G）", "ノイズ・レクイエム・アトリビュート・フォール等を継続歌唱")
        )

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#0F172A", "#334155", 18, 1)
            setPadding(dp(16), dp(12), dp(16), dp(18))
        }

        fun rebuildPetUi() {
            root.removeAllViews()
            root.addView(View(this).apply {
                background = makeModernCardBg("#475569", null, 999, 0)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(10)
                }
            })
            val hRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            hRow.addView(TextView(this).apply {
                text = "🐦 バード用ペット編成（${selectedSet.size}/${maxPets}匹）"
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            hRow.addView(TextView(this).apply {
                text = "閉じる"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeModernCardBg("#1E293B", "#475569", 999, 1)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener { dialog.dismiss() }
            })
            root.addView(hRow)

            root.addView(TextView(this).apply {
                text = "バードLv.$barLv（上限 ${maxPets}匹） ｜ 所持金 ${fmtNum(moneyState)} G（未所持ペット追加は1匹100G）"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(4), 0, dp(8))
            })

            petSpecs.forEach { (kind, title, desc) ->
                val active = kind in selectedSet
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        if (active) "#064E3B" else "#162032",
                        if (active) "#34D399" else "#334155",
                        11,
                        if (active) 2 else 1
                    )
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(7)
                    }
                    setOnClickListener {
                        if (active) {
                            selectedSet.remove(kind)
                        } else {
                            if (selectedSet.size >= maxPets) {
                                Toast.makeText(this@CharacterActivity, "バードLv.$barLv では最大${maxPets}匹までです", Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                            selectedSet.add(kind)
                        }
                        rebuildPetUi()
                    }
                }
                val r1 = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(TextView(this).apply {
                    text = title
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                r1.addView(TextView(this).apply {
                    text = if (active) "✓ 編成中" else "タップで選択"
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#94A3B8"))
                    background = makeModernCardBg(if (active) "#059669" else "#1E293B", null, 999, 0)
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                })
                card.addView(r1)
                card.addView(TextView(this).apply {
                    text = desc
                    textSize = 11f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(3), 0, 0)
                })
                root.addView(card)
            }

            root.addView(TextView(this).apply {
                text = "✨ このペット編成を反映する"
                textSize = 13f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = makeModernCardBg("#059669", "#34D399", 10, 1)
                setPadding(dp(12), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4)
                }
                setOnClickListener {
                    val chosen = BardPetRuleCatalog.PET_KINDS.filter { it in selectedSet }
                    val prev = s.effectiveBardPets().toSet()
                    val newlyBought = chosen.filter { it !in prev && ownedInventoryList.none { inv -> inv.name == "バード用ペット（$it）" && inv.quantity > 0 } }
                    val cost = newlyBought.size * BardPetRuleCatalog.MIN_PET_PRICE
                    if (cost > 0 && moneyState >= cost) {
                        moneyState -= cost
                        etMoney.setText(fmtNum(moneyState))
                        for (k in newlyBought) {
                            ownedInventoryList.add(
                                OwnedItemEntry(
                                    itemId = "gear_ma_bard_pet_$k",
                                    name = "バード用ペット（$k）",
                                    kind = "skill_item",
                                    subCategory = "バード用ペット",
                                    unitPrice = 100,
                                    quantity = 1
                                )
                            )
                        }
                        assetLogList.add(
                            0,
                            AssetLogEntry(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "自動/ペット購入",
                                expDelta = 0,
                                expAfter = initialExpState + earnedExpState + fumbleExpState,
                                moneyDelta = -cost,
                                moneyAfter = moneyState,
                                reason = "バード用ペット（${newlyBought.joinToString("・")}）を購入（MA p.160）"
                            )
                        )
                        renderOwnedInventorySection()
                        renderAssetLogsSection()
                    }
                    bardPetsState = chosen
                    setDirty(true)
                    recalculateAll()
                    dialog.dismiss()
                    Toast.makeText(this@CharacterActivity, "🐦 バード用ペット編成を更新しました: ${chosen.joinToString("・").ifBlank { "なし" }}", Toast.LENGTH_SHORT).show()
                }
            })
        }

        rebuildPetUi()
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sv = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sv != null) {
                sv.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(sv).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        dialog.show()
    }

    private fun showRenameCompanionDialog(title: String, current: String, placeholder: String, onApply: (String) -> Unit) {
        val et = EditText(this).apply {
            setText(current)
            hint = placeholder
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("決定") { _, _ -> onApply(et.text.toString().trim()) }
            .setNeutralButton("標準名に戻す") { _, _ -> onApply("") }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showMountSelectionDialog(s: CharacterSheet) {
        val ridLv = s.skillLevel("lvRid")
        val mounts = cachedMasterMounts
        if (mounts.isEmpty()) return
        val labels = mounts.map { m ->
            val eligTag = if (ridLv >= m.minLevel) "✅適正" else "🔒要Lv${m.minLevel}"
            "[$eligTag / ${m.categoryJa} Lv.${m.levelRange}] ${m.name}（貸出:${fmtNum(m.rentalPrice)}G / 購入:${fmtNum(m.price)}G）"
        }.toTypedArray()

        StyledChoiceDialog.Builder(this)
            .setTitle("騎獣を選択（現在ライダーLv.$ridLv / 所持金 ${fmtNum(s.money)}G）")
            .setItems(labels) { _, which ->
                val picked = mounts[which]
                val modes = arrayOf(
                    "💰 レンタル料金 ${fmtNum(picked.rentalPrice)}G を支払って契約（推奨）",
                    "💰 購入価格 ${fmtNum(picked.price)}G を支払って永続所有",
                    "📝 所持金消費なしで設定（購入済み・GM貸与・スフィア所持）"
                )
                StyledChoiceDialog.Builder(this)
                    .setTitle("「${picked.name}」の契約方法")
                    .setItems(modes) { _, modeIdx ->
                        when (modeIdx) {
                            0 -> {
                                if (moneyState < picked.rentalPrice) {
                                    Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(picked.rentalPrice)}G）", Toast.LENGTH_LONG).show()
                                    return@setItems
                                }
                                moneyState -= picked.rentalPrice
                                etMoney.setText(fmtNum(moneyState))
                                assetLogList.add(0, AssetLogEntry(timestamp = CharacterRepository.nowTimestamp(), source = "自動/騎獣レンタル", expDelta = 0, expAfter = initialExpState + earnedExpState + fumbleExpState, moneyDelta = -picked.rentalPrice, moneyAfter = moneyState, reason = "騎獣「${picked.name}」をレンタル契約"))
                                mountConfigState = mountConfigState.copy(enabled = true, mountId = picked.id, customName = picked.name, contractType = "rental")
                                renderAssetLogsSection()
                            }
                            1 -> {
                                if (moneyState < picked.price) {
                                    Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(picked.price)}G）", Toast.LENGTH_LONG).show()
                                    return@setItems
                                }
                                moneyState -= picked.price
                                etMoney.setText(fmtNum(moneyState))
                                assetLogList.add(0, AssetLogEntry(timestamp = CharacterRepository.nowTimestamp(), source = "自動/騎獣購入", expDelta = 0, expAfter = initialExpState + earnedExpState + fumbleExpState, moneyDelta = -picked.price, moneyAfter = moneyState, reason = "騎獣「${picked.name}」を購入所有"))
                                mountConfigState = mountConfigState.copy(enabled = true, mountId = picked.id, customName = picked.name, contractType = "owned")
                                renderAssetLogsSection()
                            }
                            else -> {
                                mountConfigState = mountConfigState.copy(enabled = true, mountId = picked.id, customName = picked.name)
                            }
                        }
                        setDirty(true)
                        recalculateAll()
                        Toast.makeText(this, "騎獣「${picked.name}」を同行設定しました", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showMountEquipmentDialog(s: CharacterSheet) {
        data class MountArmorOption(val itemName: String, val label: String, val defBonus: Int, val price: Int, val summary: String)
        data class MountAddonOption(val itemName: String, val price: Int, val effectSummary: String, val magitechOnly: Boolean = false)

        val activeMount = cachedMasterMounts.firstOrNull { it.id == mountConfigState.mountId }
        val mountName = mountConfigState.customName.ifBlank { activeMount?.name ?: "騎獣" }
        val isMagitechMount = activeMount?.subCategory == "Magitech"
        val ownedNames = ownedInventoryList.filter { it.quantity > 0 }.map { it.name }.toSet()

        val armorOptions = listOf(
            MountArmorOption("", "なし（騎獣鎧を装着しない）", 0, 0, "防護点修正 +0"),
            MountArmorOption("騎獣用の鎧（レザー）", "騎獣用の鎧（レザー）", 2, 1000, "騎獣の全部位の防護点 +2（革製馬鎧）"),
            MountArmorOption("騎獣用の鎧（チェイン）", "騎獣用の鎧（チェイン）", 4, 2000, "騎獣の全部位の防護点 +4（鎖帷子馬鎧）"),
            MountArmorOption("騎獣用の鎧（プレート）", "騎獣用の鎧（プレート）", 6, 5000, "騎獣の全部位の防護点 +6（板金馬鎧）")
        )
        val addonCatalog = listOf(
            MountAddonOption("蹄鉄", 20, "ホース系騎獣の移動速度 +1m"),
            MountAddonOption("角当て", 300, "［角］攻撃の打撃点 +1"),
            MountAddonOption("爪", 400, "［爪］攻撃の打撃点 +2"),
            MountAddonOption("牙", 500, "［牙／噛みつき］攻撃の打撃点 +2"),
            MountAddonOption("騎獣用の盾", 500, "騎獣の全部位の防護点 +1"),
            MountAddonOption("騎獣用増加装甲", 3000, "騎獣の全部位の防護点 +2"),
            MountAddonOption("騎獣用増加エンジン", 5000, "魔動機騎獣の移動速度 +5m", magitechOnly = true),
            MountAddonOption("側車", 9000, "HP +20 ／ 回避 -2 ／ 移動 -10m（同乗枠追加）", magitechOnly = true),
            MountAddonOption("信頼の側車", 60000, "HP +20 ／ 回避ペナルティなし ／ 移動 -10m", magitechOnly = true)
        )

        var selectedArmorName = mountConfigState.armorItemName
        val selectedAddons = mountConfigState.addonItemNames.toMutableSet()

        val dialog = BottomSheetDialog(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#0F172A", "#334155", 18, 1)
            setPadding(dp(15), dp(12), dp(15), dp(18))
        }
        scroll.addView(root)

        fun calcUnownedPurchaseCost(): Pair<List<Pair<String, Int>>, Int> {
            val missing = mutableListOf<Pair<String, Int>>()
            if (selectedArmorName.isNotBlank() && selectedArmorName !in ownedNames) {
                val p = armorOptions.firstOrNull { it.itemName == selectedArmorName }?.price ?: 0
                if (p > 0) missing.add(selectedArmorName to p)
            }
            for (ad in addonCatalog) {
                if (ad.itemName in selectedAddons && ad.itemName !in ownedNames) {
                    missing.add(ad.itemName to ad.price)
                }
            }
            return missing to missing.sumOf { it.second }
        }

        fun rebuildMountEquipUi() {
            root.removeAllViews()

            // ハンドル
            root.addView(View(this).apply {
                background = makeModernCardBg("#475569", null, 999, 0)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(10)
                }
            })

            // ヘッダー
            val headRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headRow.addView(TextView(this).apply {
                text = "🛡 騎獣装備の設定 — $mountName"
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            headRow.addView(TextView(this).apply {
                text = "閉じる"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeModernCardBg("#1E293B", "#475569", 999, 1)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener { dialog.dismiss() }
            })
            root.addView(headRow)

            // ショップ導線＆所持金サマリーバー
            val shopBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = makeModernCardBg("#162032", "#334155", 10, 1)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(8)
                }
            }
            val totalDefPreview = (MountRuleCalculator.MOUNT_ARMOR_BONUSES[selectedArmorName] ?: 0) +
                (if ("騎獣用の盾" in selectedAddons) 1 else 0) +
                (if ("騎獣用増加装甲" in selectedAddons) 2 else 0)
            shopBar.addView(TextView(this).apply {
                text = "💰 所持金 ${fmtNum(moneyState)} G  ｜  🛡 防護点合計 +$totalDefPreview"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FCD34D"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            shopBar.addView(TextView(this).apply {
                text = "🛒 騎獣・装備ショップ"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = makeModernCardBg("#059669", "#34D399", 999, 1)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener {
                    dialog.dismiss()
                    openShopForCurrentCharacter("mount")
                }
            })
            root.addView(shopBar)

            // Section 1: 騎獣用の鎧（排他1枠カード選択 — Spinner完全廃止）
            root.addView(TextView(this).apply {
                text = "🛡 騎獣用の鎧（1つ選択）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                setPadding(dp(2), dp(10), dp(2), dp(4))
            })

            for (ao in armorOptions) {
                val sel = selectedArmorName == ao.itemName
                val owned = ao.itemName.isEmpty() || ao.itemName in ownedNames
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        fillHex = if (sel) "#064E3B" else "#162032",
                        strokeHex = if (sel) "#34D399" else "#334155",
                        radiusDp = 11,
                        strokeDp = if (sel) 2 else 1
                    )
                    setPadding(dp(11), dp(8), dp(11), dp(8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6)
                    }
                    setOnClickListener {
                        selectedArmorName = ao.itemName
                        rebuildMountEquipUi()
                    }
                }
                val r1 = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(TextView(this).apply {
                    text = "防護+${ao.defBonus}"
                    textSize = 10f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (ao.defBonus > 0) "#FDE68A" else "#94A3B8"))
                    background = makeModernCardBg(if (ao.defBonus > 0) "#78350F" else "#1E293B", null, 6, 0)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(7)
                    }
                })
                r1.addView(TextView(this).apply {
                    text = (if (sel) "✓ " else "") + ao.label
                    textSize = 13f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                if (ao.itemName.isNotEmpty()) {
                    r1.addView(TextView(this).apply {
                        text = if (owned) "✓ 所持済" else "未所持 ${fmtNum(ao.price)}G"
                        textSize = 10f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(if (owned) "#A7F3D0" else "#FCD34D"))
                        background = makeModernCardBg(if (owned) "#065F46" else "#451A03", null, 999, 0)
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                    })
                }
                card.addView(r1)
                card.addView(TextView(this).apply {
                    text = ao.summary
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(3), 0, 0)
                })
                root.addView(card)
            }

            // Section 2: 追加騎獣装備（複数選択カード — CheckBox完全廃止）
            root.addView(TextView(this).apply {
                text = "⚔ 追加騎獣装備（複数装着可・タップでON/OFF）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                setPadding(dp(2), dp(8), dp(2), dp(4))
            })

            for (ad in addonCatalog) {
                val sel = ad.itemName in selectedAddons
                val owned = ad.itemName in ownedNames
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        fillHex = if (sel) "#0C4A6E" else "#162032",
                        strokeHex = if (sel) "#38BDF8" else "#334155",
                        radiusDp = 11,
                        strokeDp = if (sel) 2 else 1
                    )
                    setPadding(dp(11), dp(8), dp(11), dp(8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6)
                    }
                    alpha = if (ad.magitechOnly && !isMagitechMount && !sel) 0.78f else 1f
                    setOnClickListener {
                        if (sel) selectedAddons.remove(ad.itemName) else selectedAddons.add(ad.itemName)
                        rebuildMountEquipUi()
                    }
                }
                val r1 = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                if (ad.magitechOnly) {
                    r1.addView(TextView(this).apply {
                        text = "魔動機"
                        textSize = 9.5f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#67E8F9"))
                        background = makeModernCardBg("#083344", null, 6, 0)
                        setPadding(dp(6), dp(2), dp(6), dp(2))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(6)
                        }
                    })
                }
                r1.addView(TextView(this).apply {
                    text = (if (sel) "✓ " else "") + ad.itemName
                    textSize = 13f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                r1.addView(TextView(this).apply {
                    text = if (owned) "✓ 所持済" else "${fmtNum(ad.price)} G"
                    textSize = 10f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (owned) "#A7F3D0" else "#FCD34D"))
                    background = makeModernCardBg(if (owned) "#065F46" else "#1E293B", "#334155", 999, 1)
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                })
                card.addView(r1)
                card.addView(TextView(this).apply {
                    text = ad.effectSummary
                    textSize = 10.8f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(3), 0, 0)
                })
                root.addView(card)
            }

            // 下部確定アクション群
            val (missingItems, missingTotalCost) = calcUnownedPurchaseCost()
            val orderedAddons = addonCatalog.map { it.itemName }.filter { it in selectedAddons }

            if (missingItems.isNotEmpty() && moneyState >= missingTotalCost) {
                root.addView(TextView(this).apply {
                    text = "💰 未所持品を購入して装着する（計 ${fmtNum(missingTotalCost)} G）"
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = makeModernCardBg("#D97706", "#FBBF24", 11, 1)
                    setPadding(dp(12), dp(11), dp(12), dp(11))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(6)
                    }
                    setOnClickListener {
                        moneyState -= missingTotalCost
                        etMoney.setText(fmtNum(moneyState))
                        for ((nm, pr) in missingItems) {
                            ownedInventoryList.add(
                                OwnedItemEntry(
                                    itemId = "mount_eq_$nm",
                                    name = nm,
                                    kind = "gear",
                                    subCategory = "騎獣・動物関連",
                                    unitPrice = pr,
                                    quantity = 1
                                )
                            )
                        }
                        assetLogList.add(
                            0,
                            AssetLogEntry(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "自動/騎獣装備購入",
                                expDelta = 0,
                                expAfter = initialExpState + earnedExpState + fumbleExpState,
                                moneyDelta = -missingTotalCost,
                                moneyAfter = moneyState,
                                reason = "騎獣装備（${missingItems.joinToString("・") { it.first }}）を購入装着"
                            )
                        )
                        renderOwnedInventorySection()
                        renderAssetLogsSection()
                        mountConfigState = mountConfigState.copy(armorItemName = selectedArmorName, addonItemNames = orderedAddons)
                        setDirty(true)
                        recalculateAll()
                        dialog.dismiss()
                        Toast.makeText(this@CharacterActivity, "🛡 騎獣装備を購入・装着しました", Toast.LENGTH_SHORT).show()
                    }
                })
            }

            root.addView(TextView(this).apply {
                text = if (missingItems.isEmpty()) "✨ この騎獣装備を適用する"
                else "装着設定のみ反映する（購入せず適用・GM貸与等）"
                textSize = if (missingItems.isEmpty()) 13f else 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (missingItems.isEmpty()) "#FFFFFF" else "#BAE6FD"))
                background = makeModernCardBg(
                    if (missingItems.isEmpty()) "#059669" else "#1E293B",
                    if (missingItems.isEmpty()) "#34D399" else "#38BDF8",
                    11,
                    1
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
                setOnClickListener {
                    mountConfigState = mountConfigState.copy(armorItemName = selectedArmorName, addonItemNames = orderedAddons)
                    setDirty(true)
                    recalculateAll()
                    dialog.dismiss()
                    Toast.makeText(this@CharacterActivity, "🛡 騎獣装備を更新しました", Toast.LENGTH_SHORT).show()
                }
            })
        }

        rebuildMountEquipUi()
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            val sv = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sv != null) {
                sv.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(sv).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        dialog.show()
    }

    private fun showGolemSelectionDialog(s: CharacterSheet) {
        val conLv = s.skillLevel("lvCon")
        val golems = cachedMasterGolems
        if (golems.isEmpty()) return
        val labels = golems.map { g ->
            val info = GolemRuleCatalog.materialInfoFor(g.id)
            val eligTag = if (conLv >= 3 && conLv >= g.level) "✅作成可" else "🔒要操霊Lv${g.level.coerceAtLeast(3)}"
            val matTxt = info?.let { "${it.materialName} 基本${fmtNum(it.basePrice)}G/上級${fmtNum(it.superiorPrice)}G(枠${it.maxEnhanceSlots})" } ?: ""
            "[$eligTag] Lv.${g.level} ${g.name} ｜ $matTxt"
        }.toTypedArray()

        StyledChoiceDialog.Builder(this)
            .setTitle("【クリエイト・ゴーレム】機体選択（操霊Lv.$conLv / 所持金 ${fmtNum(s.money)}G）")
            .setItems(labels) { _, which ->
                val g = golems[which]
                val info = GolemRuleCatalog.materialInfoFor(g.id)
                val baseCost = info?.basePrice ?: 100
                val supCost = info?.superiorPrice ?: 200
                val supOwned = info != null && ownedInventoryList.any { it.name == info.superiorItemName && it.quantity > 0 }
                val baseOwned = info != null && ownedInventoryList.any { it.name == info.basicItemName && it.quantity > 0 }

                val opts = arrayOf(
                    if (supOwned) "🎒 所持中の「${info?.superiorItemName}」を1個消費して作成（強化枠${info?.maxEnhanceSlots ?: 2}）"
                    else "💰 上級素材 ${fmtNum(supCost)}G を購入して作成（強化枠${info?.maxEnhanceSlots ?: 2}・推奨）",
                    if (baseOwned) "🎒 所持中の「${info?.basicItemName}」を1個消費して作成（強化枠0）"
                    else "💰 基本素材 ${fmtNum(baseCost)}G を購入して作成（強化枠0）",
                    "📝 素材・所持金消費なしで設定（作成済み引き継ぎ）"
                )
                StyledChoiceDialog.Builder(this)
                    .setTitle("Lv.${g.level}「${g.name}」の素材選択")
                    .setItems(opts) { _, mIdx ->
                        when (mIdx) {
                            0 -> {
                                if (supOwned && info != null) {
                                    consumeOwnedItemByName(info.superiorItemName, 1)
                                } else {
                                    if (moneyState < supCost) {
                                        Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(supCost)}G）", Toast.LENGTH_LONG).show()
                                        return@setItems
                                    }
                                    moneyState -= supCost
                                    etMoney.setText(fmtNum(moneyState))
                                    assetLogList.add(0, AssetLogEntry(timestamp = CharacterRepository.nowTimestamp(), source = "自動/ゴーレム作成", expDelta = 0, expAfter = initialExpState + earnedExpState + fumbleExpState, moneyDelta = -supCost, moneyAfter = moneyState, reason = "「${g.name}」上級素材(${info?.materialName})を購入作成"))
                                    renderAssetLogsSection()
                                }
                                golemConfigState = golemConfigState.copy(enabled = true, golemMonsterId = g.id, customName = g.name, useSuperiorMaterial = true)
                            }
                            1 -> {
                                if (baseOwned && info != null) {
                                    consumeOwnedItemByName(info.basicItemName, 1)
                                } else {
                                    if (moneyState < baseCost) {
                                        Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(baseCost)}G）", Toast.LENGTH_LONG).show()
                                        return@setItems
                                    }
                                    moneyState -= baseCost
                                    etMoney.setText(fmtNum(moneyState))
                                    assetLogList.add(0, AssetLogEntry(timestamp = CharacterRepository.nowTimestamp(), source = "自動/ゴーレム作成", expDelta = 0, expAfter = initialExpState + earnedExpState + fumbleExpState, moneyDelta = -baseCost, moneyAfter = moneyState, reason = "「${g.name}」基本素材(${info?.materialName})を購入作成"))
                                    renderAssetLogsSection()
                                }
                                golemConfigState = golemConfigState.copy(enabled = true, golemMonsterId = g.id, customName = g.name, useSuperiorMaterial = false, enhanceItems = emptyList())
                            }
                            else -> {
                                golemConfigState = golemConfigState.copy(enabled = true, golemMonsterId = g.id, customName = g.name, useSuperiorMaterial = true)
                            }
                        }
                        renderOwnedInventorySection()
                        setDirty(true)
                        recalculateAll()
                        Toast.makeText(this, "ゴーレム「${g.name}」を作成・同行設定しました", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun consumeOwnedItemByName(targetName: String, amount: Int) {
        val idx = ownedInventoryList.indexOfFirst { it.name == targetName && it.quantity >= amount }
        if (idx >= 0) {
            val cur = ownedInventoryList[idx]
            if (cur.quantity <= amount) ownedInventoryList.removeAt(idx)
            else ownedInventoryList[idx] = cur.copy(quantity = cur.quantity - amount)
        }
    }

    private fun showGolemEnhanceDialog(s: CharacterSheet, computedG: ComputedGolemStats) {
        if (!golemConfigState.useSuperiorMaterial || computedG.maxSlots <= 0) {
            Toast.makeText(this, "基本素材で作成されたゴーレムには強化アイテムを装着できません（機体変更から上級素材を選択してください）", Toast.LENGTH_LONG).show()
            return
        }
        val sizePool = GolemRuleCatalog.enhanceItemsForSize(computedG.info.sizeTier)
        val ownedNames = ownedInventoryList.filter { it.quantity > 0 }.map { it.name }.toSet()
        val selectedNames = golemConfigState.enhanceItems.toMutableSet()

        val dialog = BottomSheetDialog(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeModernCardBg("#0F172A", "#334155", 18, 1)
            setPadding(dp(15), dp(12), dp(15), dp(18))
        }
        scroll.addView(root)

        fun rebuildGolemEnhUi() {
            root.removeAllViews()
            root.addView(View(this).apply {
                background = makeModernCardBg("#475569", null, 999, 0)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(10)
                }
            })

            val hRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            hRow.addView(TextView(this).apply {
                text = "💎 ${computedG.displayName} 強化（${selectedNames.size}/${computedG.maxSlots}枠）"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            hRow.addView(TextView(this).apply {
                text = "閉じる"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeModernCardBg("#1E293B", "#475569", 999, 1)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener { dialog.dismiss() }
            })
            root.addView(hRow)

            val shopRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = makeModernCardBg("#162032", "#334155", 10, 1)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                }
            }
            shopRow.addView(TextView(this).apply {
                text = "サイズ「${computedG.info.sizeTier}」｜所持金 ${fmtNum(moneyState)} G"
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FCD34D"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            shopRow.addView(TextView(this).apply {
                text = "🛒 素材ショップ"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = makeModernCardBg("#059669", "#34D399", 999, 1)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener {
                    dialog.dismiss()
                    openShopForCurrentCharacter("golem_material", "ゴーレム素材・強化品")
                }
            })
            root.addView(shopRow)

            for (spec in sizePool) {
                val sel = spec.itemName in selectedNames
                val isOwned = spec.itemName in ownedNames
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeModernCardBg(
                        if (sel) "#064E3B" else "#162032",
                        if (sel) "#34D399" else "#334155",
                        11,
                        if (sel) 2 else 1
                    )
                    setPadding(dp(11), dp(8), dp(11), dp(8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6)
                    }
                    setOnClickListener {
                        if (sel) {
                            selectedNames.remove(spec.itemName)
                        } else {
                            // 同系統があれば自動的に入れ替え、枠上限なら通知
                            val sameFam = sizePool.filter { it.familyKey == spec.familyKey && it.itemName in selectedNames }
                            if (sameFam.isEmpty() && selectedNames.size >= computedG.maxSlots) {
                                Toast.makeText(this@CharacterActivity, "最大${computedG.maxSlots}枠まで装着できます", Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                            sameFam.forEach { selectedNames.remove(it.itemName) }
                            selectedNames.add(spec.itemName)
                        }
                        rebuildGolemEnhUi()
                    }
                }
                val r1 = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(TextView(this).apply {
                    text = (if (sel) "✓ " else "") + spec.itemName
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                r1.addView(TextView(this).apply {
                    text = if (isOwned) "✓ 所持済" else "${fmtNum(spec.price)} G"
                    textSize = 10f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (isOwned) "#A7F3D0" else "#FCD34D"))
                    background = makeModernCardBg(if (isOwned) "#065F46" else "#1E293B", "#334155", 999, 1)
                    setPadding(dp(8), dp(2), dp(8), dp(2))
                })
                card.addView(r1)
                card.addView(TextView(this).apply {
                    text = spec.summary
                    textSize = 10.8f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(3), 0, 0)
                })
                root.addView(card)
            }

            val chosenSpecs = sizePool.filter { it.itemName in selectedNames }
            val toBuy = chosenSpecs.filter { it.itemName !in ownedNames }
            val buyCost = toBuy.sumOf { it.price }

            if (toBuy.isNotEmpty()) {
                root.addView(TextView(this).apply {
                    text = "💰 未所持品を購入して装着（計 ${fmtNum(buyCost)} G）"
                    textSize = 12.8f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = makeModernCardBg(if (moneyState >= buyCost) "#D97706" else "#334155", "#FBBF24", 11, 1)
                    setPadding(dp(12), dp(11), dp(12), dp(11))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(6)
                    }
                    setOnClickListener {
                        if (buyCost > moneyState) {
                            Toast.makeText(this@CharacterActivity, "所持金が不足しています（必要:${fmtNum(buyCost)}G）", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        moneyState -= buyCost
                        etMoney.setText(fmtNum(moneyState))
                        for (sp in toBuy) {
                            ownedInventoryList.add(
                                OwnedItemEntry(
                                    itemId = "golem_enh_${sp.itemName}",
                                    name = sp.itemName,
                                    kind = "skill_item",
                                    subCategory = "ゴーレム素材・強化品",
                                    unitPrice = sp.price,
                                    quantity = 1
                                )
                            )
                        }
                        assetLogList.add(
                            0,
                            AssetLogEntry(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "自動/ゴーレム強化購入",
                                expDelta = 0,
                                expAfter = initialExpState + earnedExpState + fumbleExpState,
                                moneyDelta = -buyCost,
                                moneyAfter = moneyState,
                                reason = "ゴーレム強化品（${toBuy.joinToString("・") { it.itemName }}）を購入"
                            )
                        )
                        renderOwnedInventorySection()
                        renderAssetLogsSection()
                        golemConfigState = golemConfigState.copy(enhanceItems = chosenSpecs.map { it.itemName })
                        setDirty(true)
                        recalculateAll()
                        dialog.dismiss()
                        Toast.makeText(this@CharacterActivity, "💎 強化アイテム ${chosenSpecs.size} 個を装着しました", Toast.LENGTH_SHORT).show()
                    }
                })
            }

            root.addView(TextView(this).apply {
                text = if (toBuy.isEmpty()) "✨ この強化アイテム構成を適用する" else "購入せず装着設定のみ反映する"
                textSize = if (toBuy.isEmpty()) 13f else 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (toBuy.isEmpty()) "#FFFFFF" else "#BAE6FD"))
                background = makeModernCardBg(
                    if (toBuy.isEmpty()) "#059669" else "#1E293B",
                    if (toBuy.isEmpty()) "#34D399" else "#38BDF8",
                    11,
                    1
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
                setOnClickListener {
                    golemConfigState = golemConfigState.copy(enhanceItems = chosenSpecs.map { it.itemName })
                    setDirty(true)
                    recalculateAll()
                    dialog.dismiss()
                    Toast.makeText(this@CharacterActivity, "💎 ゴーレム強化アイテムを更新しました", Toast.LENGTH_SHORT).show()
                }
            })
        }

        rebuildGolemEnhUi()
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            val sv = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sv != null) {
                sv.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(sv).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        dialog.show()
    }

    private fun showFamiliarPickerDialog(s: CharacterSheet) {
        val sorLv = s.skillLevel("lvSor")
        val options = listOf(
            "" to "❌ 使い魔契約を解除",
            "mon_ファミリア_lv0_ファミリア・猫" to "🐈 ファミリア・猫（真語Lv4+ / 共用MP+10・主に暗視付与）",
            "mon_ファミリア_lv0_ファミリア・蛇" to "🐍 ファミリア・蛇（真語Lv4+ / 共用MP+10・主の近接命中に毒魔法D+1）",
            "mon_ファミリア_lv0_ファミリア・鳥" to "🐦 ファミリア・鳥（真語Lv4+ / 共用MP+10・飛行偵察）",
            "mon_ファミリア_lv0_ファミリア・蛙" to "🐸 ファミリア・蛙（真語Lv4+ / 共用MP+10・水中活動）",
            "mon_ファミリア_lv0_ファミリア・蜘蛛" to "🕷 ファミリア・蜘蛛（真語Lv4+ / 共用MP+10・壁天井移動）",
            "mon_ファミリア_lv7_ファミリアⅡ・猫" to "🐈 ファミリアⅡ・猫（真語Lv11+ / 共用MP+15・暗視付与）",
            "mon_ファミリア_lv7_ファミリアⅡ・蛇" to "🐍 ファミリアⅡ・蛇（真語Lv11+ / 共用MP+15・近接毒確定D+1）",
            "mon_ファミリア_lv7_ファミリアⅡ・鳥" to "🐦 ファミリアⅡ・鳥（真語Lv11+ / 共用MP+15・高速飛行）"
        )
        StyledChoiceDialog.Builder(this)
            .setTitle("使い魔（ファミリア）の選択（現在ソーサラーLv.$sorLv）")
            .setItems(options.map { it.second }.toTypedArray()) { _, idx ->
                val (fId, _) = options[idx]
                familiarConfigState = if (fId.isEmpty()) {
                    CharacterFamiliarConfig(enabled = false)
                } else {
                    CharacterFamiliarConfig(enabled = true, familiarMonsterId = fId)
                }
                setDirty(true)
                recalculateAll()
            }
            .show()
    }


    private fun showDoorImpConfigDialog(s: CharacterSheet) {
        val demLv = s.skillLevel("lvDem")
        val cur = doorImpConfigState
        val vessel = cur.vesselSpec()
        val menu = listOf(
            "random" to "🎲 外見・性格・出会いをランダム一括決定（1d6×3・ML p.47）",
            "vessel" to "🔮 〈小魔の封入具〉を選択（現在: ${vessel.name}［${vessel.summary}］）",
            "appearance" to "👁 “扉の小魔”の外見を選択（現在: ${cur.appearance}）",
            "personality" to "💬 “扉の小魔”の性格を選択（現在: ${cur.personality}）",
            "encounter" to "📖 “扉の小魔”との出会いを選択（現在: ${cur.encounter}）",
            "rename" to "✏ 小魔の名前を設定（現在: ${cur.customName.ifBlank { "未設定" }}）",
            "disable" to "❌ “扉の小魔”設定を解除"
        )
        StyledChoiceDialog.show(
            context = this,
            title = "😈 “扉の小魔”＆封入具設定（デーモンルーラーLv.${demLv}）",
            options = menu.map { it.second }
        ) { idx ->
            when (menu[idx].first) {
                "random" -> {
                    val rolled = MonstrousLoreCatalog.CharacterDoorImpConfig.rollRandom(cur.vesselKey)
                        .copy(customName = cur.customName)
                    doorImpConfigState = rolled
                    setDirty(true)
                    recalculateAll()
                    Toast.makeText(this, "扉の小魔を決定：${rolled.appearance} ／ ${rolled.personality}", Toast.LENGTH_LONG).show()
                }
                "vessel" -> {
                    val vList = MonstrousLoreCatalog.DOOR_IMP_VESSELS
                    StyledChoiceDialog.show(
                        context = this,
                        title = "🔮 〈小魔の封入具〉の選択（ML p.29〜30）",
                        options = vList.map { "${it.name}（${it.usageSlot} / ${if (it.price > 0) "${it.price}G" else "取引不能"}）— ${it.summary}" }
                    ) { vIdx ->
                        doorImpConfigState = cur.copy(enabled = true, vesselKey = vList[vIdx].key)
                        setDirty(true)
                        recalculateAll()
                    }
                }
                "appearance" -> {
                    val aList = MonstrousLoreCatalog.DOOR_IMP_APPEARANCES
                    StyledChoiceDialog.show(
                        context = this,
                        title = "👁 “扉の小魔”の外見（ML p.47）",
                        options = aList.map { "${it.first}：${it.second}" }
                    ) { aIdx ->
                        doorImpConfigState = cur.copy(enabled = true, appearance = aList[aIdx].first)
                        setDirty(true)
                        recalculateAll()
                    }
                }
                "personality" -> {
                    val pList = MonstrousLoreCatalog.DOOR_IMP_PERSONALITIES
                    StyledChoiceDialog.show(
                        context = this,
                        title = "💬 “扉の小魔”の性格（ML p.47）",
                        options = pList.map { "${it.first}：${it.second}" }
                    ) { pIdx ->
                        doorImpConfigState = cur.copy(enabled = true, personality = pList[pIdx].first)
                        setDirty(true)
                        recalculateAll()
                    }
                }
                "encounter" -> {
                    val eList = MonstrousLoreCatalog.DOOR_IMP_ENCOUNTERS
                    StyledChoiceDialog.show(
                        context = this,
                        title = "📖 “扉の小魔”との出会い（ML p.47）",
                        options = eList.map { "${it.first}：${it.second}" }
                    ) { eIdx ->
                        doorImpConfigState = cur.copy(enabled = true, encounter = eList[eIdx].first)
                        setDirty(true)
                        recalculateAll()
                    }
                }
                "rename" -> {
                    showRenameCompanionDialog("“扉の小魔”の名前", cur.customName, "ピピ") { newName ->
                        doorImpConfigState = cur.copy(enabled = true, customName = newName)
                        setDirty(true)
                        recalculateAll()
                    }
                }
                "disable" -> {
                    doorImpConfigState = cur.copy(enabled = false)
                    setDirty(true)
                    recalculateAll()
                }
            }
        }
    }
}
