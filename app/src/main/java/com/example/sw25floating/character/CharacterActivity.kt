package com.example.sw25floating.character

import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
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
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterRace
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class CharacterActivity : AppCompatActivity() {

    private lateinit var db: Sw25Database
    private var races: List<MasterRace> = emptyList()
    private var generalSkillNames: List<String> = emptyList()
    private var godNames: List<String> = emptyList()

    private var currentId: String = ""
    private var characters: List<CharacterSheet> = emptyList()
    private var extraWeaponsFromLoad: List<WeaponEntry> = emptyList()
    private var extraArmorsFromLoad: List<ArmorEntry> = emptyList()

    private var isBindingUi: Boolean = false
    private var isSyncingFaith: Boolean = false
    private var isDirty: Boolean = false
    private var hideUnlearnedSkills: Boolean = false
    private var currentTabIndex: Int = 0

    // 技能レベル状態 (27冒険者技能) & 一般技能状態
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

    // ETパッド用参照
    private data class EtPadRowRefs(
        val labelView: TextView,
        val valView: TextView,
        val ptView: TextView,
        val growView: TextView
    )
    private val etPadRows = mutableListOf<EtPadRowRefs>()

    // 固定ヘッダー・タブViews
    private lateinit var tvHeaderTitle: TextView
    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var tvUnsavedBadge: TextView
    private lateinit var btnCharSelect: Button
    private lateinit var scrollCharBody: ScrollView
    private lateinit var tabButtons: List<TextView>
    private lateinit var tabPanels: List<LinearLayout>

    // Tab 0: 基本・能力値マトリクス・サブステ式
    private lateinit var etName: EditText
    private lateinit var spRacePicker: Spinner
    private lateinit var etRace: EditText
    private lateinit var etRaceAbility: EditText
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

    // Tab 1: 技能
    private lateinit var tvSkillsExpHeader: TextView
    private lateinit var btnToggleUnlearnedSkills: Button
    private lateinit var tvCatWarriorSummary: TextView
    private lateinit var tvCatMagicSummary: TextView
    private lateinit var tvCatOtherSummary: TextView
    private lateinit var containerSkillsWarrior: LinearLayout
    private lateinit var containerSkillsMagic: LinearLayout
    private lateinit var containerSkillsOther: LinearLayout
    private lateinit var tvCommonSkillTotal: TextView
    private lateinit var containerCommonSkills: LinearLayout

    // Tab 2: 判定パッケージ＆特技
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

    private lateinit var etCombatFeats: EditText
    private lateinit var etMysticArts: EditText
    private lateinit var etCrafts: EditText
    private lateinit var etLanguages: EditText
    private lateinit var etStatusEffects: EditText

    // Tab 3: 装備
    private lateinit var tvEquipLivePreview: TextView
    private lateinit var etWeaponName: AutoCompleteTextView
    private lateinit var spWeaponSkill: Spinner
    private lateinit var etWeaponUsage: EditText
    private lateinit var etWeaponCategory: EditText
    private lateinit var etWeaponReqStr: EditText
    private lateinit var etWeaponHit: EditText
    private lateinit var etWeaponK: EditText
    private lateinit var etWeaponC: EditText
    private lateinit var etWeaponDb: EditText
    private lateinit var etWeaponNote: EditText
    private lateinit var tvExtraWeaponsInfo: TextView
    private lateinit var etArmorName: AutoCompleteTextView
    private lateinit var etArmorCategory: EditText
    private lateinit var etArmorReqStr: EditText
    private lateinit var etArmorEva: EditText
    private lateinit var etArmorDef: EditText
    private lateinit var etAccessoriesText: EditText

    // Tab 4: 資産・名誉・履歴
    private lateinit var etMoney: EditText
    private lateinit var etDeposit: EditText
    private lateinit var etDebt: EditText
    private lateinit var etItems: EditText
    private lateinit var etHonor: EditText
    private lateinit var etDishonor: EditText
    private lateinit var etRank: EditText
    private lateinit var etHonorItems: EditText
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

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val json = YutoSheetConverter.toJson(buildSheetFromUi()).toString(2)
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "ゆとシートⅡ互換JSONを書き出しました", Toast.LENGTH_SHORT).show()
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
                        val sheet = YutoSheetConverter.fromJsonString(raw)
                        characters = CharacterRepository.upsert(this, sheet)
                        applySheetToUi(sheet, markDirty = false)
                        refreshSavedCountUi()
                        Toast.makeText(this, "「${sheet.characterName}」を読み込み保存しました", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "読込失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_character)

        db = Sw25Database.getInstance(this)
        races = db.loadRaces()
        generalSkillNames = db.loadGeneralSkillNames()
        godNames = db.loadGodNames()

        bindViews()
        setupTabs()
        setupSpinnersAndAutoComplete()
        buildAdventurerSkillRows()
        buildEtQuickPad()
        setupRealtimeWatchers()
        setupButtonActions()
        setupBackNavigationGuard()

        characters = CharacterRepository.loadAll(this)
        if (characters.isNotEmpty()) {
            applySheetToUi(characters.first(), markDirty = false)
        } else {
            applySheetToUi(CharacterSheet(), markDirty = false)
        }
        refreshSavedCountUi()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun setDirty(dirty: Boolean) {
        isDirty = dirty
        tvUnsavedBadge.visibility = if (dirty) View.VISIBLE else View.GONE
    }

    private fun guardUnsavedBefore(actionName: String, onProceed: () -> Unit) {
        if (!isDirty) {
            onProceed()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("未保存の変更があります")
            .setMessage("${actionName}の前に現在の変更を保存しますか？")
            .setPositiveButton("保存して続行") { _, _ ->
                saveCurrentCharacter(silent = true)
                onProceed()
            }
            .setNeutralButton("保存せず破棄") { _, _ ->
                setDirty(false)
                onProceed()
            }
            .setNegativeButton("キャンセル", null)
            .show()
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
        tvHeaderTitle = findViewById(R.id.tv_header_title)
        tvHeaderSubtitle = findViewById(R.id.tv_header_subtitle)
        tvUnsavedBadge = findViewById(R.id.tv_unsaved_badge)
        btnCharSelect = findViewById(R.id.btn_char_select)
        scrollCharBody = findViewById(R.id.scroll_char_body)

        tabButtons = listOf(
            findViewById(R.id.tab_btn_basic),
            findViewById(R.id.tab_btn_skills),
            findViewById(R.id.tab_btn_checks),
            findViewById(R.id.tab_btn_equip),
            findViewById(R.id.tab_btn_assets)
        )
        tabPanels = listOf(
            findViewById(R.id.panel_tab_basic),
            findViewById(R.id.panel_tab_skills),
            findViewById(R.id.panel_tab_checks),
            findViewById(R.id.panel_tab_equip),
            findViewById(R.id.panel_tab_assets)
        )

        etName = findViewById(R.id.et_char_name)
        spRacePicker = findViewById(R.id.sp_race_picker)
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
        tvAdvLevelBig = findViewById(R.id.tv_adv_level_big)

        tvSkillsExpHeader = findViewById(R.id.tv_skills_exp_header)
        btnToggleUnlearnedSkills = findViewById(R.id.btn_toggle_unlearned_skills)
        tvCatWarriorSummary = findViewById(R.id.tv_cat_warrior_summary)
        tvCatMagicSummary = findViewById(R.id.tv_cat_magic_summary)
        tvCatOtherSummary = findViewById(R.id.tv_cat_other_summary)
        containerSkillsWarrior = findViewById(R.id.container_skills_warrior)
        containerSkillsMagic = findViewById(R.id.container_skills_magic)
        containerSkillsOther = findViewById(R.id.container_skills_other)
        tvCommonSkillTotal = findViewById(R.id.tv_common_skill_total)
        containerCommonSkills = findViewById(R.id.container_common_skills)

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

        etCombatFeats = findViewById(R.id.et_combat_feats)
        etMysticArts = findViewById(R.id.et_mystic_arts)
        etCrafts = findViewById(R.id.et_crafts)
        etLanguages = findViewById(R.id.et_languages)
        etStatusEffects = findViewById(R.id.et_status_effects)

        tvEquipLivePreview = findViewById(R.id.tv_equip_live_preview)
        etWeaponName = findViewById(R.id.et_weapon_name)
        spWeaponSkill = findViewById(R.id.sp_weapon_skill)
        etWeaponUsage = findViewById(R.id.et_weapon_usage)
        etWeaponCategory = findViewById(R.id.et_weapon_category)
        etWeaponReqStr = findViewById(R.id.et_weapon_req_str)
        etWeaponHit = findViewById(R.id.et_weapon_hit)
        etWeaponK = findViewById(R.id.et_weapon_k)
        etWeaponC = findViewById(R.id.et_weapon_c)
        etWeaponDb = findViewById(R.id.et_weapon_db)
        etWeaponNote = findViewById(R.id.et_weapon_note)
        tvExtraWeaponsInfo = findViewById(R.id.tv_extra_weapons_info)
        etArmorName = findViewById(R.id.et_armor_name)
        etArmorCategory = findViewById(R.id.et_armor_category)
        etArmorReqStr = findViewById(R.id.et_armor_req_str)
        etArmorEva = findViewById(R.id.et_armor_eva)
        etArmorDef = findViewById(R.id.et_armor_def)
        etAccessoriesText = findViewById(R.id.et_accessories_text)

        etMoney = findViewById(R.id.et_char_money)
        etDeposit = findViewById(R.id.et_char_deposit)
        etDebt = findViewById(R.id.et_char_debt)
        etItems = findViewById(R.id.et_items)
        etHonor = findViewById(R.id.et_char_honor)
        etDishonor = findViewById(R.id.et_char_dishonor)
        etRank = findViewById(R.id.et_char_rank)
        etHonorItems = findViewById(R.id.et_honor_items)
        etRegNote = findViewById(R.id.et_char_reg_note)
        etAppearanceMemo = findViewById(R.id.et_appearance_memo)
        etSessionHistory = findViewById(R.id.et_session_history)
    }

    private fun setupTabs() {
        tabButtons.forEachIndexed { index, tabView ->
            tabView.setOnClickListener { switchTab(index) }
        }
    }

    private fun switchTab(index: Int) {
        currentTabIndex = index
        val primaryColor = ContextCompat.getColor(this, R.color.text_primary)
        val secondaryColor = ContextCompat.getColor(this, R.color.text_secondary)

        tabButtons.forEachIndexed { i, tv ->
            val active = i == index
            tv.setBackgroundResource(if (active) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
            tv.setTextColor(if (active) primaryColor else secondaryColor)
            tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        tabPanels.forEachIndexed { i, panel ->
            panel.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        scrollCharBody.post { scrollCharBody.scrollTo(0, 0) }
    }

    private fun currentMatchedMasterRace(): MasterRace? {
        val typedRace = etRace.text.toString().trim()
        races.firstOrNull { it.name == typedRace }?.let { return it }
        races.firstOrNull { typedRace.contains(it.name) }?.let { return it }
        val pos = spRacePicker.selectedItemPosition
        return races.getOrNull(pos)
    }

    private fun setupSpinnersAndAutoComplete() {
        val raceLabels = races.map { "${it.name} (技${it.baseTec}/体${it.basePhy}/心${it.baseSpi})" }
            .ifEmpty { listOf("人間 (技7/体7/心7)") }
        spRacePicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, raceLabels)
        spRacePicker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                races.getOrNull(position)?.let { r ->
                    if (etRace.text.toString().isBlank()) {
                        etRace.setText(r.name)
                    }
                    recalculateAll()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val pbModes = listOf("2.5式(ET)", "2.5式(ET/冒険者生)")
        spPointBuyMode.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, pbModes)
        spPointBuyMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spWeaponSkill.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            weaponSkillOptions.map { it.second }
        )
        spWeaponSkill.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingUi) return
                setDirty(true)
                recalculateAll()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        if (godNames.isNotEmpty()) {
            val godAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, godNames)
            etFaith.setAdapter(godAdapter)
            etFaith.setOnClickListener { etFaith.showDropDown() }
        }

        val allWeapons = db.searchWeapons(limit = 500)
        val weaponAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, allWeapons)
        etWeaponName.setAdapter(weaponAdapter)
        etWeaponName.setOnClickListener { etWeaponName.showDropDown() }
        etWeaponName.setOnItemClickListener { parent, _, position, _ ->
            val w = parent.getItemAtPosition(position) as? MasterWeapon ?: return@setOnItemClickListener
            etWeaponName.setText(w.name, false)
            etWeaponUsage.setText(w.usage)
            etWeaponReqStr.setText(w.reqStr.toString())
            etWeaponHit.setText(w.hit.toString())
            etWeaponK.setText(w.k.toString())
            etWeaponC.setText(w.c.toString())
            etWeaponDb.setText(w.db.toString())
            etWeaponCategory.setText(w.displayCategory)
            if (w.displayCategory.contains("ガン")) {
                selectWeaponSkillKey("lvMag")
            } else if (w.displayCategory.contains("ボウ") || w.displayCategory.contains("クロスボウ")) {
                selectWeaponSkillKey("lvSho")
            }
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "「${w.name} (${w.usage})」を反映しました", Toast.LENGTH_SHORT).show()
        }

        val allArmors = db.searchArmors(limit = 200)
        val armorAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, allArmors)
        etArmorName.setAdapter(armorAdapter)
        etArmorName.setOnClickListener { etArmorName.showDropDown() }
        etArmorName.setOnItemClickListener { parent, _, position, _ ->
            val ar = parent.getItemAtPosition(position) as? MasterArmor ?: return@setOnItemClickListener
            etArmorName.setText(ar.name, false)
            etArmorCategory.setText(ar.displayCategory)
            etArmorReqStr.setText(ar.reqStr.toString())
            etArmorDef.setText(ar.def.toString())
            etArmorEva.setText(ar.eva.toString())
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "「${ar.name}」を反映しました", Toast.LENGTH_SHORT).show()
        }
    }

    private fun selectWeaponSkillKey(key: String) {
        val idx = weaponSkillOptions.indexOfFirst { it.first == key }
        if (idx >= 0) spWeaponSkill.setSelection(idx)
    }

    private fun selectedWeaponSkillKey(): String =
        weaponSkillOptions.getOrNull(spWeaponSkill.selectedItemPosition)?.first ?: "lvFig"

    // =========================================================================
    // 27冒険者技能リスト（[-] [+] ボタン ＋ タップ直接Lv選択 ＋ プリースト信仰）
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
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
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
                    val options = (0..15).map { lv ->
                        val cost = Sw25Calc.cumulativeExp(def.expTable, lv)
                        "Lv.$lv （累計 ${fmtNum(cost)} 点）"
                    }.toTypedArray()
                    AlertDialog.Builder(this@CharacterActivity)
                        .setTitle("${def.name} のレベルを選択")
                        .setItems(options) { _, which ->
                            skillLevels[def.key] = which
                            setDirty(true)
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
                    val cur = skillLevels[def.key] ?: 0
                    if (cur < 15) {
                        skillLevels[def.key] = cur + 1
                        setDirty(true)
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

            // プリースト専用: 信仰インライン選択欄（UIイメージ p.2 準拠）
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
                    completionThreshold = 1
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

            val holder = SkillRowHolder(def, rowWrapper, tvTitle, tvRestriction, tvSubInfo, tvLevel, priestFaithInput)
            skillRowHolders[def.key] = holder

            when (def.category) {
                CharacterSheet.CAT_WARRIOR -> containerSkillsWarrior.addView(rowWrapper)
                CharacterSheet.CAT_MAGIC -> containerSkillsMagic.addView(rowWrapper)
                else -> containerSkillsOther.addView(rowWrapper)
            }
        }

        // カテゴリ見出しタップでセクション折りたたみ対応
        fun bindCategoryCollapse(headerId: Int, container: LinearLayout) {
            findViewById<LinearLayout>(headerId).setOnClickListener {
                container.visibility = if (container.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        bindCategoryCollapse(R.id.header_cat_warrior, containerSkillsWarrior)
        bindCategoryCollapse(R.id.header_cat_magic, containerSkillsMagic)
        bindCategoryCollapse(R.id.header_cat_other, containerSkillsOther)
    }

    // =========================================================================
    // 一般技能（動的行追加・削除・Lvステッパー）
    // =========================================================================
    private fun renderCommonSkillRows() {
        containerCommonSkills.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        if (commonSkillItems.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "一般技能は未登録です（「＋ 行追加」で追加）"
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            containerCommonSkills.addView(emptyTv)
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
                    completionThreshold = 1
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
                        if (item.level < 10) {
                            item.level += 1
                            tvLv.text = item.level.toString()
                            setDirty(true)
                            updateCommonSkillTotalLabel()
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
                        updateCommonSkillTotalLabel()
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
        tvCommonSkillTotal.text = "合計レベル: $total"
    }

    // =========================================================================
    // ETポイント割り振り＆成長 ワンタップ +/- パッド
    // =========================================================================
    private fun buildEtQuickPad() {
        layoutEtPad.removeAllViews()
        etPadRows.clear()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)

        val title = TextView(this).apply {
            text = "ワンタップ調整（左：A〜Fダイス値＆ET消費Pt ／ 右：成長回数）"
            textSize = 10.5f
            setTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
        }
        layoutEtPad.addView(title)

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
    // 全入力リアルタイム監視（再計算ボタン不要化）
    // =========================================================================
    private fun setupRealtimeWatchers() {
        val calcInputs = listOf(
            etName, etRace, etRaceAbility, etSin,
            etTec, etPhy, etSpi,
            etA, etB, etC, etD, etE, etF,
            etGrowA, etGrowB, etGrowC, etGrowD, etGrowE, etGrowF,
            etAddA, etAddB, etAddC, etAddD, etAddE, etAddF,
            etVitResistAdd, etMndResistAdd, etHpAdd, etMpAdd, etExp,
            etMonsterLoreAdd, etInitiativeAdd, etMobilityAdd,
            etPackTecAdd, etPackAgiAdd, etPackObsAdd, etPackKnoAdd,
            etWeaponName, etWeaponUsage, etWeaponCategory, etWeaponReqStr,
            etWeaponHit, etWeaponK, etWeaponC, etWeaponDb, etWeaponNote,
            etArmorName, etArmorCategory, etArmorReqStr, etArmorEva, etArmorDef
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
            etCombatFeats, etMysticArts, etCrafts, etLanguages, etStatusEffects,
            etAccessoriesText, etMoney, etDeposit, etDebt, etItems,
            etHonor, etDishonor, etRank, etHonorItems, etRegNote,
            etAppearanceMemo, etSessionHistory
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

        // 基本タブの信仰欄 ⇔ プリースト行の信仰欄を双方向同期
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
    }

    // =========================================================================
    // ボタンイベント類
    // =========================================================================
    private fun setupButtonActions() {
        findViewById<Button>(R.id.btn_char_back).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        findViewById<Button>(R.id.btn_char_save).setOnClickListener {
            saveCurrentCharacter(silent = false)
        }

        btnCharSelect.setOnClickListener {
            guardUnsavedBefore("キャラクター切替") { showCharacterPicker() }
        }

        findViewById<Button>(R.id.btn_char_new).setOnClickListener {
            guardUnsavedBefore("新規キャラクター作成") {
                applySheetToUi(CharacterSheet(characterName = "新規キャラ"), markDirty = true)
                switchTab(0)
                Toast.makeText(this, "新規作成フォームを開きました", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btn_char_delete).setOnClickListener {
            if (currentId.isBlank()) return@setOnClickListener
            val targetName = etName.text.toString().ifBlank { "このキャラクター" }
            AlertDialog.Builder(this)
                .setTitle("削除確認")
                .setMessage("「$targetName」を削除しますか？")
                .setPositiveButton("削除") { _, _ ->
                    characters = CharacterRepository.delete(this, currentId)
                    if (characters.isNotEmpty()) {
                        applySheetToUi(characters.first(), markDirty = false)
                    } else {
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

        findViewById<Button>(R.id.btn_apply_race).setOnClickListener {
            val race = races.getOrNull(spRacePicker.selectedItemPosition) ?: return@setOnClickListener
            applyMasterRaceToForm(race, rollDice = false)
            Toast.makeText(this, "「${race.name}」の基礎値・特徴・初期言語を反映しました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_roll_af_dice).setOnClickListener {
            val race = currentMatchedMasterRace() ?: races.firstOrNull() ?: return@setOnClickListener
            if (spPointBuyMode.selectedItemPosition == 1) {
                // 冒険者生まれ: 技・体・心も 2d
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
                etTec.setText("7")
                etPhy.setText("7")
                etSpi.setText("7")
            }
            val initVals = Sw25Calc.defaultEtInitialValues(race)
            val afInputs = listOf(etA, etB, etC, etD, etE, etF)
            initVals.forEachIndexed { i, v -> afInputs[i].setText(v.toString()) }
            layoutEtPad.visibility = View.VISIBLE
            setDirty(true)
            recalculateAll()
            Toast.makeText(this, "ETポイント割り振り初期値（0pt基準）をセットしました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_toggle_et_pad).setOnClickListener {
            layoutEtPad.visibility = if (layoutEtPad.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.btn_open_autobuild).setOnClickListener {
            showAutoBuildDialog()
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
                    recalculateAll()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        }

        findViewById<Button>(R.id.btn_add_common_skill).setOnClickListener {
            commonSkillItems.add(MutableCommonSkill("", 1))
            setDirty(true)
            renderCommonSkillRows()
        }

        findViewById<Button>(R.id.btn_pick_feat).setOnClickListener { showFeatPicker() }
        findViewById<Button>(R.id.btn_pick_art).setOnClickListener { showArtPicker() }

        findViewById<Button>(R.id.btn_link_preset).setOnClickListener {
            val sheet = saveCurrentCharacter(silent = true)
            val weapon = sheet.weapons.first()
            val calcDb = sheet.calcWeaponDb(weapon)
            val activeSlot = PresetRepository.getActiveSlot(this)
            PresetRepository.saveSlot(
                context = this,
                slot = activeSlot,
                name = "${sheet.characterName.take(4)}:${weapon.name.take(5)}",
                baseK = weapon.k,
                baseCritical = weapon.critical,
                baseDb = calcDb
            )
            Toast.makeText(
                this,
                "プリセット枠${activeSlot + 1}に反映しました (k${weapon.k} @${weapon.critical} db$calcDb)",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun saveCurrentCharacter(silent: Boolean): CharacterSheet {
        val sheet = buildSheetFromUi()
        currentId = sheet.id
        characters = CharacterRepository.upsert(this, sheet)
        setDirty(false)
        refreshSavedCountUi()
        recalculateAll()
        if (!silent) {
            Toast.makeText(this, "「${sheet.characterName}」を保存しました", Toast.LENGTH_SHORT).show()
        }
        return sheet
    }

    private fun applyMasterRaceToForm(race: MasterRace, rollDice: Boolean) {
        etRace.setText(race.name)
        etTec.setText(race.baseTec.toString())
        etPhy.setText(race.basePhy.toString())
        etSpi.setText(race.baseSpi.toString())
        etRaceAbility.setText(formatJsonNameList(race.featuresJson, "name"))
        etLanguages.setText(formatJsonNameList(race.languagesJson, null))
        etSin.setText(race.taint.toString())
        if (rollDice) {
            etA.setText(rollDiceExpr(race.diceA).toString())
            etB.setText(rollDiceExpr(race.diceB).toString())
            etC.setText(rollDiceExpr(race.diceC).toString())
            etD.setText(rollDiceExpr(race.diceD).toString())
            etE.setText(rollDiceExpr(race.diceE).toString())
            etF.setText(rollDiceExpr(race.diceF).toString())
        }
        setDirty(true)
        recalculateAll()
    }

    private fun showAutoBuildDialog() {
        if (races.isEmpty()) return
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(4))
        }
        val spMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@CharacterActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "① 能力値のみ（ダイス自動振り）",
                    "② 能力値＋種族特徴・初期言語・穢れ",
                    "③ おまかせ一括（技能・特技・初期武器まで）"
                )
            )
            setSelection(2)
        }
        val spRace = Spinner(this).apply {
            adapter = ArrayAdapter(this@CharacterActivity, android.R.layout.simple_spinner_dropdown_item, races.map { it.name })
            setSelection(spRacePicker.selectedItemPosition.coerceIn(0, races.lastIndex))
        }
        val spRole = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@CharacterActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "前衛戦士（ファイター2 / スカウト1）",
                    "軽戦士（フェンサー2 / スカウト1）",
                    "射手（シューター2 / レンジャー1）",
                    "魔法使い（ソーサラー2 / セージ1）",
                    "神官（プリースト2 / セージ1）"
                )
            )
        }

        fun addLabeled(label: String, v: View) {
            container.addView(TextView(this).apply {
                text = label
                textSize = 11.5f
                setPadding(0, dp(6), 0, dp(2))
            })
            container.addView(v)
        }
        addLabeled("ビルド範囲", spMode)
        addLabeled("種族（全21種）", spRace)
        addLabeled("役割テンプレート（③選択時）", spRole)

        AlertDialog.Builder(this)
            .setTitle("おまかせ一括ビルド")
            .setView(container)
            .setPositiveButton("実行") { _, _ ->
                val mode = spMode.selectedItemPosition
                val race = races[spRace.selectedItemPosition]
                spRacePicker.setSelection(spRace.selectedItemPosition)

                etTec.setText(race.baseTec.toString())
                etPhy.setText(race.basePhy.toString())
                etSpi.setText(race.baseSpi.toString())
                etA.setText(rollDiceExpr(race.diceA).toString())
                etB.setText(rollDiceExpr(race.diceB).toString())
                etC.setText(rollDiceExpr(race.diceC).toString())
                etD.setText(rollDiceExpr(race.diceD).toString())
                etE.setText(rollDiceExpr(race.diceE).toString())
                etF.setText(rollDiceExpr(race.diceF).toString())

                if (mode >= 1) {
                    etRace.setText(race.name)
                    etRaceAbility.setText(formatJsonNameList(race.featuresJson, "name"))
                    etLanguages.setText(formatJsonNameList(race.languagesJson, null))
                    etSin.setText(race.taint.toString())
                }

                if (mode >= 2) {
                    val role = spRole.selectedItem.toString()
                    skillLevels.keys.toList().forEach { skillLevels[it] = 0 }
                    val (skillMap, feat, wInfo) = when {
                        role.contains("ファイター") -> Triple(mapOf("lvFig" to 2, "lvSco" to 1), "《全力攻撃Ⅰ》", "ロングソード" to "lvFig")
                        role.contains("フェンサー") -> Triple(mapOf("lvFen" to 2, "lvSco" to 1), "《必殺攻撃Ⅰ》", "サーベル" to "lvFen")
                        role.contains("シューター") -> Triple(mapOf("lvSho" to 2, "lvRan" to 1), "《ターゲッティング》", "ロングボウ" to "lvSho")
                        role.contains("プリースト") -> Triple(mapOf("lvPri" to 2, "lvSag" to 1), "《魔法拡大/数》", "クォータースタッフ" to "lvFig")
                        else -> Triple(mapOf("lvSor" to 2, "lvSag" to 1), "《ターゲッティング》", "メイジスタッフ" to "lvFig")
                    }
                    skillMap.forEach { (k, v) -> skillLevels[k] = v }
                    etCombatFeats.setText(feat)
                    selectWeaponSkillKey(wInfo.second)
                    db.searchWeapons(wInfo.first, limit = 1).firstOrNull()?.let { w ->
                        etWeaponName.setText(w.name, false)
                        etWeaponUsage.setText(w.usage)
                        etWeaponReqStr.setText(w.reqStr.toString())
                        etWeaponHit.setText(w.hit.toString())
                        etWeaponK.setText(w.k.toString())
                        etWeaponC.setText(w.c.toString())
                        etWeaponDb.setText(w.db.toString())
                        etWeaponCategory.setText(w.displayCategory)
                    }
                }
                setDirty(true)
                recalculateAll()
                Toast.makeText(this, "「${race.name}」で自動ビルドしました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showFeatPicker() {
        val input = EditText(this).apply { hint = "特技名で検索（空欄で一覧）" }
        AlertDialog.Builder(this)
            .setTitle("DBから戦闘特技を検索")
            .setView(input)
            .setPositiveButton("検索") { _, _ ->
                val list = db.searchFeats(input.text.toString()).take(60)
                if (list.isEmpty()) {
                    Toast.makeText(this, "該当なし", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                AlertDialog.Builder(this)
                    .setTitle("追加する戦闘特技")
                    .setItems(list.map { it.toString() }.toTypedArray()) { _, which ->
                        val cur = etCombatFeats.text.toString().trim()
                        etCombatFeats.setText(if (cur.isEmpty()) list[which].name else "$cur\n${list[which].name}")
                    }.show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showArtPicker() {
        val input = EditText(this).apply { hint = "練技・呪歌・賦術などを検索" }
        AlertDialog.Builder(this)
            .setTitle("DBから練技・賦術等を検索")
            .setView(input)
            .setPositiveButton("検索") { _, _ ->
                val list = db.searchArts(input.text.toString()).take(60)
                if (list.isEmpty()) {
                    Toast.makeText(this, "該当なし", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                AlertDialog.Builder(this)
                    .setTitle("追加する技を選択")
                    .setItems(list.map { it.toString() }.toTypedArray()) { _, which ->
                        val cur = etCrafts.text.toString().trim()
                        val entry = "[${list[which].artType}] ${list[which].name}"
                        etCrafts.setText(if (cur.isEmpty()) entry else "$cur\n$entry")
                    }.show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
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
        btnCharSelect.text = "切替(${characters.size})"
    }

    private fun showCharacterPicker() {
        if (characters.isEmpty()) {
            Toast.makeText(this, "保存済みキャラクターがいません", Toast.LENGTH_SHORT).show()
            return
        }
        val names = characters.map {
            "${it.characterName}（Lv.${it.adventurerLevel()} / ${it.race} / 残EXP ${fmtNum(it.remainingExp())}）"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("キャラクター選択")
            .setItems(names) { _, which ->
                applySheetToUi(characters[which], markDirty = false)
            }
            .show()
    }

    // =========================================================================
    // CharacterSheet ⇔ UI 変換
    // =========================================================================
    private fun applySheetToUi(s: CharacterSheet, markDirty: Boolean) {
        isBindingUi = true
        try {
            currentId = s.id
            extraWeaponsFromLoad = if (s.weapons.size > 1) s.weapons.drop(1) else emptyList()
            extraArmorsFromLoad = if (s.armors.size > 1) s.armors.drop(1) else emptyList()

            etName.setText(s.characterName)
            etGroup.setText(s.group)
            etTags.setText(s.tags)
            etAka.setText(s.aka)
            etAkaRuby.setText(s.akaRuby)
            etPlayer.setText(s.playerName)
            etExp.setText(s.exp.toString())
            etMoney.setText(s.money.toString())
            etDeposit.setText(s.deposit.toString())
            etDebt.setText(s.debt.toString())
            etHonor.setText(s.honor.toString())
            etDishonor.setText(s.dishonor.toString())
            etRank.setText(s.adventurerRank)
            etRegNote.setText(s.regulationNote)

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

            etMonsterLoreAdd.setText(s.monsterLoreAdd.toString())
            etInitiativeAdd.setText(s.initiativeAdd.toString())
            etMobilityAdd.setText(s.mobilityAdd.toString())
            etPackTecAdd.setText(s.packTecAdd.toString())
            etPackAgiAdd.setText(s.packAgiAdd.toString())
            etPackObsAdd.setText(s.packObsAdd.toString())
            etPackKnoAdd.setText(s.packKnoAdd.toString())

            etCombatFeats.setText(s.combatFeatsText)
            etMysticArts.setText(s.mysticArtsText)
            etCrafts.setText(s.craftsText)
            etLanguages.setText(s.languagesText)
            etStatusEffects.setText(s.statusEffectNote)
            etItems.setText(s.itemsText)
            etHonorItems.setText(s.honorItemsText)
            etAppearanceMemo.setText(s.appearanceMemo)
            etSessionHistory.setText(s.sessionHistoryText)

            val w = s.weapons.firstOrNull() ?: WeaponEntry()
            etWeaponName.setText(w.name, false)
            selectWeaponSkillKey(w.skillKey)
            etWeaponUsage.setText(w.usage)
            etWeaponReqStr.setText(w.reqStr.toString())
            etWeaponHit.setText(w.hitMod.toString())
            etWeaponK.setText(w.k.toString())
            etWeaponC.setText(w.critical.toString())
            etWeaponDb.setText(w.extraDb.toString())
            etWeaponCategory.setText(w.category)
            etWeaponNote.setText(w.note)

            if (extraWeaponsFromLoad.isNotEmpty()) {
                tvExtraWeaponsInfo.visibility = View.VISIBLE
                tvExtraWeaponsInfo.text = "※他にサブ武器 ${extraWeaponsFromLoad.size} 件を保持中（保存時に維持されます）"
            } else {
                tvExtraWeaponsInfo.visibility = View.GONE
            }

            val ar = s.armors.firstOrNull() ?: ArmorEntry()
            etArmorName.setText(ar.name, false)
            etArmorCategory.setText(ar.category)
            etArmorReqStr.setText(ar.reqStr.toString())
            etArmorDef.setText(ar.defPoint.toString())
            etArmorEva.setText(ar.evaMod.toString())

            etAccessoriesText.setText(
                s.accessories.joinToString("\n") {
                    "${it.slot}: ${it.name}" + if (it.note.isNotBlank()) " (${it.note})" else ""
                }
            )
        } finally {
            isBindingUi = false
        }
        setDirty(markDirty)
        recalculateAll()
    }

    private fun buildSheetFromUi(): CharacterSheet {
        fun EditText.num(): Int = text.toString().trim().toIntOrNull() ?: 0
        fun EditText.str(): String = text.toString().trim()

        val activeSkills = skillLevels.filterValues { it > 0 }
        val validCommons = commonSkillItems
            .filter { it.name.isNotBlank() }
            .map { CommonSkillEntry(it.name.trim(), it.level.coerceIn(1, 15)) }
        val commonSummaryText = validCommons.joinToString(" / ") { "${it.name} ${it.level}" }

        val mainWeapon = WeaponEntry(
            name = etWeaponName.str().ifEmpty { "武器" },
            usage = etWeaponUsage.str().ifEmpty { "1H" },
            reqStr = etWeaponReqStr.num(),
            hitMod = etWeaponHit.num(),
            k = etWeaponK.num().coerceIn(0, 100),
            critical = etWeaponC.num().let { if (it <= 0) 10 else it }.coerceAtLeast(3),
            extraDb = etWeaponDb.num(),
            category = etWeaponCategory.str().ifEmpty { "ソード" },
            skillKey = selectedWeaponSkillKey(),
            note = etWeaponNote.str()
        )
        val mainArmor = ArmorEntry(
            name = etArmorName.str(),
            category = etArmorCategory.str().ifEmpty { "非金属鎧" },
            reqStr = etArmorReqStr.num(),
            defPoint = etArmorDef.num(),
            evaMod = etArmorEva.num()
        )
        val accList = etAccessoriesText.str().lines()
            .filter { it.isNotBlank() }
            .map { line ->
                val parts = line.split(":", limit = 2)
                if (parts.size == 2) {
                    val slot = parts[0].trim()
                    val rest = parts[1].trim()
                    if (rest.endsWith(")") && rest.contains(" (")) {
                        val nPart = rest.substringBeforeLast(" (").trim()
                        val notePart = rest.substringAfterLast(" (").removeSuffix(")").trim()
                        AccessoryEntry(slot, nPart, notePart)
                    } else {
                        AccessoryEntry(slot, rest)
                    }
                } else {
                    AccessoryEntry("他", line.trim())
                }
            }
            .ifEmpty { CharacterSheet.defaultAccessories() }

        val parsedExp = etExp.text.toString().trim().toIntOrNull() ?: 3000

        return CharacterSheet(
            id = currentId.ifBlank { UUID.randomUUID().toString() },
            group = etGroup.str().ifEmpty { "pc" },
            tags = etTags.str(),
            characterName = etName.str().ifEmpty { "名称未入力" },
            aka = etAka.str(),
            akaRuby = etAkaRuby.str(),
            playerName = etPlayer.str(),
            exp = parsedExp,
            money = etMoney.num(),
            deposit = etDeposit.num(),
            debt = etDebt.num(),
            honor = etHonor.num(),
            dishonor = etDishonor.num(),
            adventurerRank = etRank.str(),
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
            commonClassesText = commonSummaryText,
            combatFeatsText = etCombatFeats.str(),
            mysticArtsText = etMysticArts.str(),
            craftsText = etCrafts.str(),
            languagesText = etLanguages.str(),
            statusEffectNote = etStatusEffects.str(),
            itemsText = etItems.str(),
            honorItemsText = etHonorItems.str(),
            appearanceMemo = etAppearanceMemo.str(),
            sessionHistoryText = etSessionHistory.str(),
            weapons = listOf(mainWeapon) + extraWeaponsFromLoad,
            armors = listOf(mainArmor) + extraArmorsFromLoad,
            accessories = accList,
            commonSkills = validCommons,
            monsterLoreAdd = etMonsterLoreAdd.num(),
            initiativeAdd = etInitiativeAdd.num(),
            mobilityAdd = etMobilityAdd.num(),
            packTecAdd = etPackTecAdd.num(),
            packAgiAdd = etPackAgiAdd.num(),
            packObsAdd = etPackObsAdd.num(),
            packKnoAdd = etPackKnoAdd.num(),
            pointBuyMode = if (spPointBuyMode.selectedItemPosition == 1) "et_adventurer" else "et_normal"
        )
    }

    // =========================================================================
    // リアルタイム全自動計算・UI反映
    // =========================================================================
    private fun recalculateAll() {
        val s = buildSheetFromUi()
        val matchedRace = currentMatchedMasterRace()
        val unselectableSet = matchedRace?.let { parseStringSetFromJson(it.unselectableSkillsJson) } ?: emptySet()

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
        tvHeaderTitle.text = if (rawName.isEmpty()) "（名称未入力）" else rawName
        tvHeaderSubtitle.text = "Lv.$advLv / ${s.race}  |  残EXP ${fmtNum(remExp)} / ${fmtNum(s.exp)}"
        tvHeaderSubtitle.setTextColor(if (remExp < 0) colorRed else colorSecondary)

        // 2. 能力値マトリクス更新
        val diceSpecs = matchedRace?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
        val diceLetters = listOf("A", "B", "C", "D", "E", "F")
        val lblViews = listOf(tvLblA, tvLblB, tvLblC, tvLblD, tvLblE, tvLblF)
        for (i in 0 until 6) {
            lblViews[i].text = "${diceLetters[i]} (${diceSpecs[i]})"
        }

        fun fmtStatTotal(baseOnly: Int, total: Int, add: Int): String =
            if (add == 0) "$total" else "$total(${baseOnly})"

        tvBaseDex.text = fmtStatTotal(s.dexBaseOnly(), s.dex(), s.sttAddA)
        tvBaseAgi.text = fmtStatTotal(s.agiBaseOnly(), s.agi(), s.sttAddB)
        tvBaseStr.text = fmtStatTotal(s.strBaseOnly(), s.str(), s.sttAddC)
        tvBaseVit.text = fmtStatTotal(s.vitBaseOnly(), s.vit(), s.sttAddD)
        tvBaseInt.text = fmtStatTotal(s.intBaseOnly(), s.intel(), s.sttAddE)
        tvBaseMnd.text = fmtStatTotal(s.mndBaseOnly(), s.mnd(), s.sttAddF)

        tvBonusDex.text = s.dexB().toString()
        tvBonusAgi.text = s.agiB().toString()
        tvBonusStr.text = s.strB().toString()
        tvBonusVit.text = s.vitB().toString()
        tvBonusInt.text = s.intB().toString()
        tvBonusMnd.text = s.mndB().toString()

        tvGrowSum.text = s.growthTotal().toString()

        // ETポイント割り振り算出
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

        // ETクイック調整パッド表示同期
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

        // 3. サブステータス式更新
        tvFormulaVitRes.text = "${advLv}+${s.vitB()}+"
        tvTotalVitRes.text = "= ${s.vitResist()}"

        val raceMndBonus = s.raceMndResistBonus()
        tvFormulaMndRes.text = if (raceMndBonus > 0) {
            "${advLv}+${s.mndB()}+種${raceMndBonus}+"
        } else {
            "${advLv}+${s.mndB()}+"
        }
        tvTotalMndRes.text = "= ${s.mndResist()}"

        tvFormulaHp.text = "${advLv * 3}+${s.vit()}+"
        tvTotalHp.text = "= ${s.maxHp()}"

        if (s.hasNoMp()) {
            tvFormulaMp.text = "なし(マナ不干渉)+"
            tvTotalMp.text = "= 0"
        } else {
            val raceMp = s.raceMpBonus()
            tvFormulaMp.text = if (raceMp > 0) {
                "${s.magicLvSum() * 3}+${s.mnd()}+種${raceMp}+"
            } else {
                "${s.magicLvSum() * 3}+${s.mnd()}+"
            }
            tvTotalMp.text = "= ${s.maxMp()}"
        }

        tvExpRemainSummary.text = "${fmtNum(remExp)} ／ "
        tvExpRemainSummary.setTextColor(if (remExp < 0) colorRed else colorPrimary)
        tvAdvLevelBig.text = advLv.toString()

        // 4. 技能タブ更新
        val overWarn = if (remExp < 0) " 【経験点超過！】" else ""
        tvSkillsExpHeader.text =
            "冒険者Lv: $advLv  |  使用: ${fmtNum(usedExp)}  |  残: ${fmtNum(remExp)} / ${fmtNum(s.exp)}$overWarn"
        tvSkillsExpHeader.setTextColor(if (remExp < 0) colorRed else colorPrimary)

        var warCount = 0; var warExp = 0
        var magCount = 0; var magExp = 0
        var othCount = 0; var othExp = 0

        CharacterSheet.SKILL_DEFS.forEach { def ->
            val holder = skillRowHolders[def.key] ?: return@forEach
            val lv = s.skillLevel(def.key)
            val cum = if (lv > 0) Sw25Calc.cumulativeExp(def.expTable, lv) else 0
            val nextDiff = Sw25Calc.nextLevelDiffExp(def.expTable, lv)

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
                val nextStr = if (nextDiff != null) " (次Lv +${fmtNum(nextDiff)})" else " (上限)"
                holder.tvSubInfo.text = "累計 ${fmtNum(cum)}点$nextStr$magicExtra"
            } else {
                holder.tvTitle.setTextColor(colorSecondary)
                holder.tvTitle.setTypeface(null, Typeface.NORMAL)
                holder.tvLevel.setTextColor(colorSecondary)
                holder.tvSubInfo.text = "Lv1習得: ${if (def.expTable == "A") "1,000" else "500"}点"
            }

            holder.rootView.visibility = if (hideUnlearnedSkills && lv == 0) View.GONE else View.VISIBLE
        }

        tvCatWarriorSummary.text = "習得 $warCount / 6 | ${fmtNum(warExp)}点"
        tvCatMagicSummary.text = "習得 $magCount / 10 | ${fmtNum(magExp)}点"
        tvCatOtherSummary.text = "習得 $othCount / 11 | ${fmtNum(othExp)}点"

        // 5. 判定パッケージ更新
        val sagLv = s.skillLevel("lvSag")
        val ridLv = s.skillLevel("lvRid")
        val loreBase = s.monsterKnowledgeBase()
        val lorePackNote = if (s.packKnoAdd != 0) " (知識補正${if (s.packKnoAdd > 0) "+" else ""}${s.packKnoAdd}込)" else ""
        tvMonsterLoreDetail.text = when {
            sagLv == 0 && ridLv == 0 -> "未習得（平目 2d6・弱点看破不可）$lorePackNote"
            sagLv >= ridLv -> "セージLv$sagLv + 知力B${s.intB()}$lorePackNote"
            else -> "ライダーLv$ridLv + 知力B${s.intB()}（※弱点看破は要騎芸）$lorePackNote"
        }
        tvMonsterLoreBase.text = "${loreBase + s.packKnoAdd} + "
        tvMonsterLoreTotal.text = "= ${s.monsterKnowledge()}"

        val scoLv = s.skillLevel("lvSco")
        val warLv = s.skillLevel("lvWar")
        val initBase = s.initiativeBase()
        val initPackNote = if (s.packAgiAdd != 0) " (運動補正${if (s.packAgiAdd > 0) "+" else ""}${s.packAgiAdd}込)" else ""
        tvInitiativeDetail.text = when {
            scoLv == 0 && warLv == 0 -> "未習得（平目 2d6）$initPackNote"
            scoLv >= warLv -> "スカウトLv$scoLv + 敏捷B${s.agiB()}$initPackNote"
            else -> "ウォーリーダーLv$warLv + 敏捷B${s.agiB()}$initPackNote"
        }
        tvInitiativeBase.text = "${initBase + s.packAgiAdd} + "
        tvInitiativeTotal.text = "= ${s.initiative()}"

        tvLimitMove.text = "${s.limitMove()} m"
        tvNormalMoveBase.text = "${s.agi()}+"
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
            val raceMag = s.raceMagicPowerBonus()
            val raceMagNote = if (raceMag > 0) "+種族$raceMag" else ""
            tvMagicPowerList.text = learnedMagics.joinToString("\n") { def ->
                val lv = s.skillLevel(def.key)
                "・${def.name} Lv.$lv : 魔力 ${s.magicPower(def.key)} （Lv$lv + 知力B${s.intB()}$raceMagNote）"
            }
            tvMagicPowerList.setTextColor(colorPrimary)
        }

        // 6. 装備ライブプレビュー更新
        val mainW = s.weapons.first()
        val mainA = s.armors.first()
        val meleeEvaLv = listOf("lvFig", "lvGra", "lvBat", "lvFen").maxOfOrNull { s.skillLevel(it) } ?: 0
        val evaTotal = (if (meleeEvaLv > 0) meleeEvaLv + s.agiB() else 0) + s.armors.sumOf { it.evaMod }
        val defTotal = s.armors.sumOf { it.defPoint } + s.raceDefBonus()
        val wSkillName = CharacterSheet.SKILL_DEF_MAP[mainW.skillKey]?.name ?: "戦士"
        val dbVal = s.calcWeaponDb(mainW)
        val dbSign = if (dbVal >= 0) "+$dbVal" else "$dbVal"
        tvEquipLivePreview.text =
            "【${mainW.name} ($wSkillName)】 命中: ${s.calcWeaponHit(mainW)}  |  k${mainW.k} @${mainW.critical} db$dbSign\n" +
                "【防具: ${mainA.name.ifBlank { "なし" }}】 回避基準値: $evaTotal  |  合計防護点: $defTotal"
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
        if (alc > 0) {
            rows.add(PackRow("アルケミスト ($alc)", alc, "—", "—", "—", "${alc + s.intB() + s.packKnoAdd}*"))
        }

        val geo = s.skillLevel("lvGeo")
        if (geo > 0) {
            rows.add(PackRow("ジオマンサー ($geo)", geo, "—", "—", "${geo + s.intB() + s.packObsAdd}*", "—"))
        }

        val bar = s.skillLevel("lvBar")
        if (bar > 0) {
            rows.add(PackRow("バード ($bar)", bar, "—", "—", "—", "${bar + s.intB() + s.packKnoAdd}*"))
        }

        val war = s.skillLevel("lvWar")
        if (war > 0) {
            rows.add(PackRow("ウォーリーダー ($war)", war, "—", "${war + s.agiB() + s.packAgiAdd}*", "—", "—"))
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
}
