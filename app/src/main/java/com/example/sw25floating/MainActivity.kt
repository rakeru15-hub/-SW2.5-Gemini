package com.example.sw25floating

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.calc.CalcPreset
import com.example.sw25floating.calc.FloatingCalcService
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.calc.RatingCalculator
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.CharacterActivity
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowGenerator
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.character.OutlawProfileBuilder
import com.example.sw25floating.character.OutlawProfileCatalog
import com.example.sw25floating.character.SampleCharacterCatalog
import com.example.sw25floating.character.Sw25Calc
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.character.YutoSheetConverter
import com.example.sw25floating.data.AdventureBackupManager
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.StatModifier
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.DataManagementUiHelper
import com.example.sw25floating.scenario.BattleMasteryArenaEngine
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.ModernLogAndDailyLifeUiHelper
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.TownHubUiHelper
import com.example.sw25floating.world.WorldFacilityDialogs
import com.example.sw25floating.world.WorldMapActivity
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * 縦画面スマートフォンRPGスタイル ホーム＆下部5タブ統合ハブ
 * - Tab 0 [🏠 ホーム]: 看板冒険者ショーケース（台詞・ミニ編成アイコン）・現在地メインクエスト出撃・2×2クイックタイル（パーティ一覧の直置きを廃止）
 * - Tab 1 [🛡 編成]: 出撃パーティ ／ 待機ベンチ ／ 同行フェロー の3セグメント切替管理
 * - Tab 2 [✨ 作成・募集]: 中央ガチャ枠相当の『冒険者の酒場』（運命邂逅ランダム経歴スカウト召喚・ゼロから自由作成・OPB一括作成・公式英雄カタログ全38種）
 * - Tab 3 [⚔ 出撃]: オープンワールド世界地図・アルフレイムの闘技場・フリー戦闘/ヘクスSRPG・全公式キャンペーン直行バナー
 * - Tab 4 [🧰 拠点・設定]: ショップ・流派道場・鍛冶/アビス工房・MOD管理・折りたたみ式フローティング威力計算機
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val KV_HOME_SHOWCASE_CHAR_ID = "home_showcase_char_id"
        private const val TAB_HOME = 0
        private const val TAB_TOWN = 1
        private const val TAB_PARTY = 2
        private const val TAB_RECRUIT = 3
        private const val TAB_QUEST = 4
        private const val TAB_MENU = 5
    }

    private lateinit var db: Sw25Database
    private lateinit var calculator: RatingCalculator

    // 上部ステータスHUD
    private lateinit var tvHudRegionName: TextView
    private lateinit var tvHudGold: TextView
    private lateinit var tvHudHonor: TextView
    private lateinit var tvHudCalendarAndParty: TextView
    private lateinit var scrollHomeBody: ScrollView

    // 下部6タブ＆パネル（現在地タブ追加）
    private lateinit var navTabHome: LinearLayout
    private lateinit var navTabTown: LinearLayout
    private lateinit var navTabParty: LinearLayout
    private lateinit var navTabRecruit: LinearLayout
    private lateinit var navTabQuest: LinearLayout
    private lateinit var navTabMenu: LinearLayout
    private lateinit var tvNavLabelHome: TextView
    private lateinit var tvNavLabelTown: TextView
    private lateinit var tvNavLabelParty: TextView
    private lateinit var tvNavLabelRecruit: TextView
    private lateinit var tvNavLabelQuest: TextView
    private lateinit var tvNavLabelMenu: TextView

    private lateinit var panelTabHome: LinearLayout
    private lateinit var panelTabTown: LinearLayout
    private lateinit var panelTabParty: LinearLayout
    private lateinit var panelTabRecruit: LinearLayout
    private lateinit var panelTabQuest: LinearLayout
    private lateinit var panelTabMenu: LinearLayout
    private lateinit var containerCurrentTownHub: LinearLayout
    private val townHubState = TownHubUiHelper.State()

    // Tab 0: ホーム
    private lateinit var containerHomeHeroStage: LinearLayout
    private lateinit var tvHomeQuestEyebrow: TextView
    private lateinit var tvHomeQuestTitle: TextView
    private lateinit var tvHomeQuestSub: TextView
    private lateinit var btnHomeQuestGo: Button

    // Tab 1: 編成
    private lateinit var tvPartySectionTitle: TextView
    private lateinit var tvPartySummaryBanner: TextView
    private lateinit var subtabPartyActive: TextView
    private lateinit var subtabPartyStandby: TextView
    private lateinit var subtabPartyFellows: TextView
    private lateinit var containerPartyMembers: LinearLayout
    private lateinit var containerStandbyMembers: LinearLayout
    private lateinit var containerPartyFellows: LinearLayout

    // Tab 2: 作成・募集（酒場）
    private lateinit var tvSampleCatalogTitle: TextView
    private lateinit var containerSampleSeriesChips: LinearLayout
    private lateinit var containerSampleRoleChips: LinearLayout
    private lateinit var etSampleSearch: EditText
    private lateinit var containerSampleCatalog: LinearLayout

    // Tab 3: 出撃
    private lateinit var containerCampaignBanners: LinearLayout

    // Tab 4: 拠点・設定（折りたたみフローティング計算機含む）
    private lateinit var cardFloatingCalcToggle: LinearLayout
    private lateinit var tvFloatingCompactHint: TextView
    private lateinit var tvFloatingAccordionState: TextView
    private lateinit var layoutFloatingCalcBody: LinearLayout
    private lateinit var tvPermissionStatus: TextView
    private lateinit var btnOverlayPermission: Button
    private lateinit var btnStartFloating: Button
    private lateinit var btnStopFloating: Button
    private lateinit var etRating: EditText
    private lateinit var etCrit: EditText
    private lateinit var etDb: EditText
    private lateinit var btnCalc: Button
    private lateinit var tvResult: TextView
    private lateinit var tvDetail: TextView
    private lateinit var spLinkedCharacter: Spinner
    private lateinit var btnSyncCharPresets: Button
    private lateinit var tvSelectedPreset: TextView
    private lateinit var presetButtons: List<Button>
    private lateinit var btnPresetSave: Button
    private lateinit var btnPresetBuff: Button
    private lateinit var btnPresetRename: Button
    private lateinit var btnPresetDelete: Button

    private var savedCharacters: List<CharacterSheet> = emptyList()
    private var presets: List<CalcPreset> = emptyList()
    private var activeSlot: Int = 0
    private var isUpdatingCharSpinner: Boolean = false

    private var activeBottomTab: Int = 0
    private var activePartySubTab: Int = 0 // 0=出撃パーティ, 1=待機ベンチ, 2=同行フェロー
    private var isStandbyFellowsExpanded: Boolean = false
    private var isFloatingCalcExpanded: Boolean = false
    private var showcaseSpeechIndex: Int = 0

    private var selectedSampleSeries: SampleCharacterCatalog.SeriesFilter = SampleCharacterCatalog.SeriesFilter.ALL
    private var selectedSampleRole: SampleCharacterCatalog.RoleFilter = SampleCharacterCatalog.RoleFilter.ALL
    private var sampleSearchQuery: String = ""

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            startOverlayService()
        }

    private val importPackLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val summary = DataPackImporter.importJsonPack(db, raw)
                        Toast.makeText(this, summary.toDisplayMessage(), Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "MODパック読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val exportModSampleLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val sample = DataPackImporter.buildSampleModTemplateJson()
                    contentResolver.openOutputStream(uri)?.use { it.write(sample.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "MODサンプルJSONを書き出しました", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "書き出し失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    private var pendingYutoExportSheet: CharacterSheet? = null
    private var pendingYutoImportJoinParty: Boolean = true

    private val exportAdventureBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val json = AdventureBackupManager.exportAdventureDataJson(this)
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "これまでの冒険データ全体をエクスポートしました", Toast.LENGTH_LONG).show()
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
                        DataManagementUiHelper.showBackupImportPreviewBottomSheet(this, raw) {
                            reloadCharactersAndPresets()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "バックアップ読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val exportYutoCharacterLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val target = pendingYutoExportSheet ?: return@registerForActivityResult
                    pendingYutoExportSheet = null
                    val json = YutoSheetConverter.toJson(target).toString(2)
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "「${target.characterName}」のゆとシートⅡ互換JSONを保存しました", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "ゆとシート出力失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    private val importYutoCharacterLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val trimmed = raw.trim().removePrefix("\uFEFF")
                        val inspection = AdventureBackupManager.inspectAndPreviewInputJson(this, trimmed)
                        if (inspection.kind == AdventureBackupManager.DetectedInputKind.ADVENTURE_BACKUP) {
                            DataManagementUiHelper.showBackupImportPreviewBottomSheet(this, trimmed) {
                                reloadCharactersAndPresets()
                            }
                        } else {
                            val notes = mutableListOf<String>()
                            val imported = if (trimmed.startsWith("[")) {
                                val arr = org.json.JSONArray(trimmed)
                                var first: CharacterSheet? = null
                                for (i in 0 until arr.length()) {
                                    val o = arr.optJSONObject(i) ?: continue
                                    val s = AdventureBackupManager.importSingleYutoCharacter(
                                        context = this,
                                        rawObj = o,
                                        forceInParty = pendingYutoImportJoinParty,
                                        overwriteTargetId = null,
                                        notesOut = notes
                                    )
                                    if (first == null) first = s
                                }
                                first ?: throw IllegalArgumentException("有効なキャラクターデータがありません")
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
                                    forceInParty = pendingYutoImportJoinParty,
                                    overwriteTargetId = null,
                                    notesOut = notes
                                )
                            }
                            reloadCharactersAndPresets()
                            val convMsg = if (notes.isNotEmpty()) "（自動コンバート${notes.distinct().size}件適用）" else ""
                            Toast.makeText(this, "「${imported.characterName}」を取り込みました！$convMsg", Toast.LENGTH_LONG).show()
                            openCharacterStatusScreen(imported.id)
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "ゆとシート読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private fun openCharacterStatusScreen(charId: String) {
        if (charId.isBlank()) return
        startActivity(
            Intent(this, CharacterActivity::class.java)
                .putExtra(CharacterActivity.EXTRA_CHAR_ID, charId)
                .putExtra(CharacterActivity.EXTRA_OPEN_TAB, CharacterActivity.TAB_INDEX_STATUS)
        )
    }

    private fun openUnifiedDataHubSheet() {
        DataManagementUiHelper.showAdventureAndYutoHubBottomSheet(
            ctx = this,
            characters = savedCharacters,
            onRequestExportBackupFile = {
                exportAdventureBackupLauncher.launch(AdventureBackupManager.defaultBackupFileName())
            },
            onRequestImportBackupFile = {
                importAdventureBackupLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onRequestImportYutoFile = { joinParty ->
                pendingYutoImportJoinParty = joinParty
                importYutoCharacterLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onRequestExportYutoFile = { targetSheet ->
                pendingYutoExportSheet = targetSheet
                val fname = targetSheet.characterName.trim().ifEmpty { "sw25_character" }
                exportYutoCharacterLauncher.launch("${fname}.json")
            },
            onCharactersChanged = { imported ->
                reloadCharactersAndPresets()
                if (imported != null) openCharacterStatusScreen(imported.id)
            }
        )
    }

    private fun openYutoFocusedSheet() {
        DataManagementUiHelper.showYutoSheetHubBottomSheet(
            ctx = this,
            characters = savedCharacters,
            currentEditingSheet = null,
            onRequestImportYutoFile = { joinParty, _ ->
                pendingYutoImportJoinParty = joinParty
                importYutoCharacterLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onRequestExportYutoFile = { targetSheet ->
                pendingYutoExportSheet = targetSheet
                val fname = targetSheet.characterName.trim().ifEmpty { "sw25_character" }
                exportYutoCharacterLauncher.launch("${fname}.json")
            },
            onImportedSheetReady = { imported, _ ->
                reloadCharactersAndPresets()
                openCharacterStatusScreen(imported.id)
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = Sw25Database.getInstance(this)
        calculator = RatingCalculator(this)

        bindViews()
        setupBottomNavigation()
        setupHomeAndQuestActions()
        setupPartyAndRecruitActions()
        setupMenuAndFloatingToolsActions()

        reloadCharactersAndPresets()
        switchBottomTab(TAB_HOME)
    }

    override fun onResume() {
        super.onResume()
        RaxiaWorldRepository.tryAutoDeliverReadyCraftOrders(this, showToast = true)
        val victory = RaxiaWorldRepository.consumePendingCombatVictory(this)
        if (victory != null) {
            when (victory.sourceKind) {
                "abyss_guardian", "northern_abyss" -> {
                    townHubState.subTabIndex = TownHubUiHelper.SUBTAB_ABYSS
                    Toast.makeText(this, "🏆 守護魔神を撃破！『現在地』の魔域タブから〈奈落の核〉を破壊してシャードを回収できます！", Toast.LENGTH_LONG).show()
                }
                "guild_quest" -> {
                    townHubState.subTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
                    Toast.makeText(this, "🏆 依頼標的を討伐！冒険者ギルドで達成報告を行えます！", Toast.LENGTH_LONG).show()
                }
            }
        }
        updatePermissionStatus()
        reloadCharactersAndPresets()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun bindViews() {
        tvHudRegionName = findViewById(R.id.tv_hud_region_name)
        tvHudGold = findViewById(R.id.tv_hud_gold)
        tvHudHonor = findViewById(R.id.tv_hud_honor)
        tvHudCalendarAndParty = findViewById(R.id.tv_hud_calendar_and_party)
        scrollHomeBody = findViewById(R.id.scroll_home_body)

        navTabHome = findViewById(R.id.nav_tab_home)
        navTabTown = findViewById(R.id.nav_tab_town)
        navTabParty = findViewById(R.id.nav_tab_party)
        navTabRecruit = findViewById(R.id.nav_tab_recruit)
        navTabQuest = findViewById(R.id.nav_tab_quest)
        navTabMenu = findViewById(R.id.nav_tab_menu)
        tvNavLabelHome = findViewById(R.id.tv_nav_label_home)
        tvNavLabelTown = findViewById(R.id.tv_nav_label_town)
        tvNavLabelParty = findViewById(R.id.tv_nav_label_party)
        tvNavLabelRecruit = findViewById(R.id.tv_nav_label_recruit)
        tvNavLabelQuest = findViewById(R.id.tv_nav_label_quest)
        tvNavLabelMenu = findViewById(R.id.tv_nav_label_menu)

        panelTabHome = findViewById(R.id.panel_tab_home)
        panelTabTown = findViewById(R.id.panel_tab_town)
        panelTabParty = findViewById(R.id.panel_tab_party)
        panelTabRecruit = findViewById(R.id.panel_tab_recruit)
        panelTabQuest = findViewById(R.id.panel_tab_quest)
        panelTabMenu = findViewById(R.id.panel_tab_menu)
        containerCurrentTownHub = findViewById(R.id.container_current_town_hub)

        containerHomeHeroStage = findViewById(R.id.container_home_hero_stage)
        tvHomeQuestEyebrow = findViewById(R.id.tv_home_quest_eyebrow)
        tvHomeQuestTitle = findViewById(R.id.tv_home_quest_title)
        tvHomeQuestSub = findViewById(R.id.tv_home_quest_sub)
        btnHomeQuestGo = findViewById(R.id.btn_home_quest_go)

        tvPartySectionTitle = findViewById(R.id.tv_party_section_title)
        tvPartySummaryBanner = findViewById(R.id.tv_party_summary_banner)
        subtabPartyActive = findViewById(R.id.subtab_party_active)
        subtabPartyStandby = findViewById(R.id.subtab_party_standby)
        subtabPartyFellows = findViewById(R.id.subtab_party_fellows)
        containerPartyMembers = findViewById(R.id.container_party_members)
        containerStandbyMembers = findViewById(R.id.container_standby_members)
        containerPartyFellows = findViewById(R.id.container_party_fellows)

        tvSampleCatalogTitle = findViewById(R.id.tv_sample_catalog_title)
        containerSampleSeriesChips = findViewById(R.id.container_sample_series_chips)
        containerSampleRoleChips = findViewById(R.id.container_sample_role_chips)
        etSampleSearch = findViewById(R.id.et_sample_search)
        containerSampleCatalog = findViewById(R.id.container_sample_catalog)

        containerCampaignBanners = findViewById(R.id.container_campaign_banners)

        cardFloatingCalcToggle = findViewById(R.id.card_floating_calc_toggle)
        tvFloatingCompactHint = findViewById(R.id.tv_floating_compact_hint)
        tvFloatingAccordionState = findViewById(R.id.tv_floating_accordion_state)
        layoutFloatingCalcBody = findViewById(R.id.layout_floating_calc_body)
        tvPermissionStatus = findViewById(R.id.tv_permission_status)
        btnOverlayPermission = findViewById(R.id.btn_overlay_permission)
        btnStartFloating = findViewById(R.id.btn_start_floating)
        btnStopFloating = findViewById(R.id.btn_stop_floating)
        etRating = findViewById(R.id.et_rating)
        etCrit = findViewById(R.id.et_crit)
        etDb = findViewById(R.id.et_db)
        btnCalc = findViewById(R.id.btn_calc)
        tvResult = findViewById(R.id.tv_result)
        tvDetail = findViewById(R.id.tv_detail)

        spLinkedCharacter = findViewById(R.id.sp_linked_character)
        btnSyncCharPresets = findViewById(R.id.btn_sync_char_presets)
        tvSelectedPreset = findViewById(R.id.tv_selected_preset)
        presetButtons = listOf(
            findViewById(R.id.btn_preset_0),
            findViewById(R.id.btn_preset_1),
            findViewById(R.id.btn_preset_2),
            findViewById(R.id.btn_preset_3),
            findViewById(R.id.btn_preset_4),
            findViewById(R.id.btn_preset_5)
        )
        btnPresetSave = findViewById(R.id.btn_preset_save)
        btnPresetBuff = findViewById(R.id.btn_preset_buff)
        btnPresetRename = findViewById(R.id.btn_preset_rename)
        btnPresetDelete = findViewById(R.id.btn_preset_delete)
    }

    // =========================================================================
    // 下部5タブ切替（ホーム ／ 編成 ／ 作成・募集［ガチャ枠］ ／ 出撃 ／ 拠点・設定）
    // =========================================================================
    private fun setupBottomNavigation() {
        navTabHome.setOnClickListener { switchBottomTab(TAB_HOME) }
        navTabTown.setOnClickListener { switchBottomTab(TAB_TOWN) }
        navTabParty.setOnClickListener { switchBottomTab(TAB_PARTY) }
        navTabRecruit.setOnClickListener { switchBottomTab(TAB_RECRUIT) }
        navTabQuest.setOnClickListener { switchBottomTab(TAB_QUEST) }
        navTabMenu.setOnClickListener { switchBottomTab(TAB_MENU) }
    }

    private fun switchBottomTab(index: Int) {
        activeBottomTab = index
        val panels = listOf(panelTabHome, panelTabTown, panelTabParty, panelTabRecruit, panelTabQuest, panelTabMenu)
        panels.forEachIndexed { i, panel ->
            panel.visibility = if (i == index) View.VISIBLE else View.GONE
        }

        val colActive = Color.parseColor("#38BDF8")
        val colIdle = ContextCompat.getColor(this, R.color.text_secondary)

        val standardTabs = listOf(
            TAB_HOME to (navTabHome to tvNavLabelHome),
            TAB_TOWN to (navTabTown to tvNavLabelTown),
            TAB_PARTY to (navTabParty to tvNavLabelParty),
            TAB_QUEST to (navTabQuest to tvNavLabelQuest),
            TAB_MENU to (navTabMenu to tvNavLabelMenu)
        )
        for ((tabIdx, pair) in standardTabs) {
            val (box, lbl) = pair
            val isSel = tabIdx == index
            box.setBackgroundResource(if (isSel) R.drawable.bg_tab_active else 0)
            lbl.setTextColor(if (isSel) colActive else colIdle)
            lbl.setTypeface(null, if (isSel) Typeface.BOLD else Typeface.NORMAL)
        }

        // ガチャ枠［✨ 作成・募集］は専用グラデーションピル装飾
        val isRecruit = index == TAB_RECRUIT
        navTabRecruit.setBackgroundResource(
            if (isRecruit) R.drawable.bg_rpg_nav_center_active else R.drawable.bg_rpg_nav_center_idle
        )
        tvNavLabelRecruit.setTextColor(Color.parseColor(if (isRecruit) "#FFFFFF" else "#FDE68A"))

        scrollHomeBody.post { scrollHomeBody.scrollTo(0, 0) }
        when (index) {
            TAB_HOME -> renderHomeLobbySection()
            TAB_TOWN -> renderCurrentTownTabSection()
            TAB_PARTY -> renderPartyFormationSection()
            TAB_RECRUIT -> renderSampleCatalogSection()
            TAB_QUEST -> renderCampaignQuestHubSection()
        }
    }

    private fun renderCurrentTownTabSection() {
        TownHubUiHelper.renderHomeCurrentTownTab(
            ctx = this,
            db = db,
            container = containerCurrentTownHub,
            state = townHubState,
            onStateChanged = {
                updateTopHudBar()
                renderHomeLobbySection()
                renderCurrentTownTabSection()
            },
            onOpenFullWorldMap = { openMapCanvas ->
                startActivity(
                    Intent(this, WorldMapActivity::class.java)
                        .putExtra(WorldMapActivity.EXTRA_OPEN_MAP_CANVAS, openMapCanvas)
                )
            }
        )
    }

    // =========================================================================
    // アクション配線（ホーム・出撃・編成・酒場スカウト・拠点ワークショップ）
    // =========================================================================
    private fun setupHomeAndQuestActions() {
        findViewById<View>(R.id.layout_hud_region_chip).setOnClickListener {
            switchBottomTab(TAB_TOWN)
        }
        findViewById<View>(R.id.tile_home_world_map).setOnClickListener {
            switchBottomTab(TAB_TOWN)
        }
        findViewById<View>(R.id.tile_home_free_battle).setOnClickListener {
            startActivity(Intent(this, CombatActivity::class.java))
        }
        findViewById<View>(R.id.tile_home_daily_life).setOnClickListener {
            ModernLogAndDailyLifeUiHelper.showDailyLifePartyBottomSheet(
                activity = this,
                db = db,
                onSwitchToRecruit = { switchBottomTab(TAB_RECRUIT) }
            ) {
                reloadCharactersAndPresets()
            }
        }
        findViewById<View>(R.id.tile_home_shop).setOnClickListener {
            launchRegionalShop()
        }
        findViewById<Button>(R.id.btn_home_quick_rest).setOnClickListener {
            openCurrentLocationRestOrInn()
        }
        findViewById<Button>(R.id.btn_home_open_logs).setOnClickListener {
            ModernLogAndDailyLifeUiHelper.showModernAdventureLogBottomSheet(this) {
                renderHomeLobbySection()
            }
        }

        findViewById<Button>(R.id.btn_quest_open_world_map).setOnClickListener {
            startActivity(Intent(this, WorldMapActivity::class.java))
        }
        findViewById<Button>(R.id.btn_quest_open_arena).setOnClickListener {
            townHubState.subTabIndex = TownHubUiHelper.SUBTAB_ABYSS
            switchBottomTab(TAB_TOWN)
        }
        findViewById<Button>(R.id.btn_quest_open_combat).setOnClickListener {
            startActivity(Intent(this, CombatActivity::class.java))
        }
    }

    private fun openCurrentLocationRestOrInn() {
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId } ?: return
        val localInn = db.loadWorldFacilities(curReg.id).firstOrNull { it.facilityType == "inn" }
        if (localInn != null) {
            WorldFacilityDialogs.showInnDialog(this, curReg, localInn) {
                reloadCharactersAndPresets()
            }
        } else {
            val calAfter = RaxiaWorldRepository.advanceWorldHours(this, 6)
            val livingMsg = RaxiaWorldRepository.lastLivingExpenseSettlement?.let { " ｜ ${it.summaryLine}" }.orEmpty()
            RaxiaWorldRepository.appendTravelLog(
                this,
                "【休息】「${curReg.name.substringBefore("（")}」で野営・小休止をとり態勢を整えた（+6時間経過）。"
            )
            reloadCharactersAndPresets()
            Toast.makeText(this, "⛺ 野営で6時間休息しました（${calAfter.formatDisplay()}$livingMsg）", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchRegionalShop() {
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val localShops = db.loadWorldFacilities(curRegId).filter { it.facilityType == "shop" }
        val partyFirst = savedCharacters.firstOrNull { it.inParty }
        val linkedId = partyFirst?.id ?: currentLinkedSheet()?.id ?: ""
        if (localShops.isEmpty()) {
            val curRegName = db.loadWorldRegions().firstOrNull { it.id == curRegId }?.name?.substringBefore("（") ?: "現在地"
            Toast.makeText(this, "現在地「$curRegName」には店舗がありません（所持品の確認のみ開きます）", Toast.LENGTH_LONG).show()
        }
        startActivity(
            Intent(this, ShopActivity::class.java)
                .putExtra(ShopActivity.EXTRA_CHAR_ID, linkedId)
                .putExtra(ShopActivity.EXTRA_REGION_ID, curRegId)
                .putExtra(ShopActivity.EXTRA_FACILITY_ID, localShops.firstOrNull()?.id.orEmpty())
        )
    }

    private fun setupPartyAndRecruitActions() {
        findViewById<Button>(R.id.btn_open_characters).setOnClickListener {
            openUnifiedDataHubSheet()
        }
        findViewById<Button>(R.id.btn_import_yutosheet_pc)?.setOnClickListener {
            openYutoFocusedSheet()
        }

        subtabPartyActive.setOnClickListener { switchPartySubTab(0) }
        subtabPartyStandby.setOnClickListener { switchPartySubTab(1) }
        subtabPartyFellows.setOnClickListener { switchPartySubTab(2) }

        // 酒場ランダム冒険者スカウト（Lv2 / Lv4）
        findViewById<Button>(R.id.btn_gacha_scout_lv2).setOnClickListener {
            rollAndShowTavernDestinyScoutDialog(isLevel4 = false)
        }
        findViewById<Button>(R.id.btn_gacha_scout_lv4).setOnClickListener {
            rollAndShowTavernDestinyScoutDialog(isLevel4 = true)
        }

        findViewById<Button>(R.id.btn_create_new_pc).setOnClickListener {
            startActivity(
                Intent(this, CharacterActivity::class.java)
                    .putExtra(CharacterActivity.EXTRA_CREATE_NEW, true)
            )
        }
        findViewById<Button>(R.id.btn_quick_opb_autobuild).setOnClickListener {
            startActivity(
                Intent(this, CharacterActivity::class.java)
                    .putExtra(CharacterActivity.EXTRA_CREATE_NEW, true)
                    .putExtra(CharacterActivity.EXTRA_OPEN_OPB_AUTOBUILD, true)
            )
        }

        findViewById<Button>(R.id.btn_recruit_ar_party).setOnClickListener {
            recruitRecommendedParty(
                ids = SampleCharacterCatalog.RECOMMENDED_AR_PARTY_IDS,
                partyTitle = "AR新種族4人パーティ"
            )
        }
        findViewById<Button>(R.id.btn_recruit_core_party).setOnClickListener {
            recruitRecommendedParty(
                ids = SampleCharacterCatalog.RECOMMENDED_CORE_PARTY_IDS,
                partyTitle = "王道4人パーティ"
            )
        }

        etSampleSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                sampleSearchQuery = s?.toString().orEmpty()
                renderSampleCatalogSection()
            }
        })
    }

    private fun switchPartySubTab(subIdx: Int) {
        activePartySubTab = subIdx
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val subTabs = listOf(subtabPartyActive, subtabPartyStandby, subtabPartyFellows)
        subTabs.forEachIndexed { idx, tv ->
            val sel = idx == subIdx
            tv.setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
            tv.setTextColor(if (sel) colorPrimary else colorSecondary)
            tv.setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
        }
        containerPartyMembers.visibility = if (subIdx == 0) View.VISIBLE else View.GONE
        containerStandbyMembers.visibility = if (subIdx == 1) View.VISIBLE else View.GONE
        containerPartyFellows.visibility = if (subIdx == 2) View.VISIBLE else View.GONE
    }

    private fun setupMenuAndFloatingToolsActions() {
        findViewById<View>(R.id.tile_menu_shop).setOnClickListener {
            launchRegionalShop()
        }
        findViewById<View>(R.id.tile_menu_dojo).setOnClickListener {
            val candidates = savedCharacters.filter { it.inParty }.ifEmpty { savedCharacters }
            if (candidates.isEmpty()) {
                Toast.makeText(this, "先に『作成・募集』タブで冒険者を作成またはスカウトしてください", Toast.LENGTH_SHORT).show()
                switchBottomTab(TAB_RECRUIT)
                return@setOnClickListener
            }
            if (candidates.size == 1) {
                MartialSchoolCatalog.showMartialSchoolWorkshopDialog(this, db, candidates.first()) {
                    reloadCharactersAndPresets()
                }
            } else {
                StyledChoiceDialog.show(
                    ctx = this,
                    icon = "🥋",
                    title = "流派・秘伝道場を訪ねる冒険者を選択",
                    items = candidates.map { "${it.characterName}（Lv.${it.adventurerLevel()} ${it.race} ｜ 残名誉:${it.remainingHonorPoints()}点）" }.toTypedArray()
                ) { idx ->
                    val picked = candidates.getOrNull(idx) ?: return@show
                    MartialSchoolCatalog.showMartialSchoolWorkshopDialog(this, db, picked) {
                        reloadCharactersAndPresets()
                    }
                }
            }
        }
        findViewById<View>(R.id.tile_menu_forge).setOnClickListener {
            val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
            val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId } ?: db.loadWorldRegions().firstOrNull()
            if (curReg == null) return@setOnClickListener
            val localForge = db.loadWorldFacilities(curReg.id).firstOrNull { it.facilityType in setOf("forge", "abyss_forge") }
            WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(
                ctx = this,
                region = curReg,
                facility = localForge,
                abyssFocusOnly = false
            ) {
                reloadCharactersAndPresets()
            }
        }
        findViewById<View>(R.id.tile_menu_sheets).setOnClickListener {
            openYutoFocusedSheet()
        }
        findViewById<Button>(R.id.btn_export_adventure_backup)?.setOnClickListener {
            exportAdventureBackupLauncher.launch(AdventureBackupManager.defaultBackupFileName())
        }
        findViewById<Button>(R.id.btn_import_adventure_backup)?.setOnClickListener {
            importAdventureBackupLauncher.launch(arrayOf("application/json", "text/*"))
        }

        // フローティング計算機アコーディオン開閉（初期状態は折りたたみ）
        cardFloatingCalcToggle.setOnClickListener {
            isFloatingCalcExpanded = !isFloatingCalcExpanded
            layoutFloatingCalcBody.visibility = if (isFloatingCalcExpanded) View.VISIBLE else View.GONE
            tvFloatingAccordionState.text = if (isFloatingCalcExpanded) "▼ 閉じる" else "▶ 開く"
        }

        setupToolsAndPresetsActions()
    }

    // =========================================================================
    // 上部HUD ＆ Tab 0: ホーム（マイページ／看板キャラ＆メインクエスト）描画
    // =========================================================================
    private fun canAnySkillLevelUp(pc: CharacterSheet): Boolean {
        val remExp = pc.remainingExp()
        return CharacterSheet.SKILL_DEFS.any { sk ->
            val cur = pc.skillLevel(sk.key)
            val diff = Sw25Calc.nextLevelDiffExp(sk.expTable, cur)
            diff != null && remExp >= diff
        }
    }

    private fun updateTopHudBar() {
        val partyList = savedCharacters.filter { it.inParty }
        val standbyList = savedCharacters.filter { !it.inParty }
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId }
        val cal = RaxiaWorldRepository.loadCalendar(this)

        val totalGold = partyList.sumOf { it.money }
        val bestHonor = partyList.maxOfOrNull { it.honor } ?: savedCharacters.maxOfOrNull { it.honor } ?: 0

        tvHudRegionName.text = "📍 ${curReg?.name ?: "ハーヴェス王国"}"
        tvHudGold.text = "💰 ${fmtNum(totalGold)} G"
        tvHudHonor.text = "🎖 $bestHonor"

        val anyLevelUp = partyList.any { canAnySkillLevelUp(it) }
        tvNavLabelParty.text = if (anyLevelUp) "編成●" else "編成"

        tvHudCalendarAndParty.text = if (partyList.isEmpty()) {
            "${cal.formatDisplay()} ｜ パーティ未編成（『作成・募集』で冒険者を迎えよう）"
        } else {
            val avgLv = String.format(Locale.JAPAN, "%.1f", partyList.map { it.adventurerLevel() }.average())
            "${cal.formatDisplay()} ｜ 出撃 ${partyList.size}名（平均Lv.$avgLv）/ 待機 ${standbyList.size}名"
        }
    }

    private fun renderHomeLobbySection() {
        containerHomeHeroStage.removeAllViews()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        val partyList = savedCharacters.filter { it.inParty }
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId }

        // --- 1. 看板冒険者ショーケースステージ ---
        if (partyList.isEmpty()) {
            containerHomeHeroStage.addView(TextView(this).apply {
                text = "✦ ADVENTURER'S GUILD LOBBY ✦"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
            })
            containerHomeHeroStage.addView(TextView(this).apply {
                text = "酒場で最初の冒険者を作成・スカウトしよう！"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                setPadding(0, dp(4), 0, dp(4))
            })
            containerHomeHeroStage.addView(TextView(this).apply {
                text = "中央下の『✨ 作成・募集』タブから、ランダム経歴スカウト召喚・ゼロからの自由作成・公式サンプル英雄（全${SampleCharacterCatalog.ALL_SAMPLES.size}種）を選べます。"
                textSize = 11.5f
                setLineSpacing(dp(2).toFloat(), 1f)
                setTextColor(colorSecondary)
                setPadding(0, 0, 0, dp(10))
            })
            containerHomeHeroStage.addView(Button(this).apply {
                text = "✨ 冒険者の酒場（作成・募集）へ進む"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7C3AED"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42))
                setOnClickListener { switchBottomTab(TAB_RECRUIT) }
            })
        } else {
            val savedShowcaseId = db.getKv(KV_HOME_SHOWCASE_CHAR_ID, "")
            val leader = partyList.firstOrNull { it.id == savedShowcaseId } ?: partyList.first()
            val canGrowLeader = canAnySkillLevelUp(leader)
            val anyGrowInParty = partyList.any { canAnySkillLevelUp(it) }

            // 上段：看板キャラアバター(74dp) ＋ 二つ名・名前 ＋ 看板切替ボタン
            val topStageRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val avatarView = PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = PixelArtIconRenderer.resolveForCharacterSheet(leader),
                sizeDp = 74,
                bgHex = "#090E1A",
                borderHex = if (leader.isFrontlinePreferred()) "#F59E0B" else "#38BDF8"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
                setOnClickListener {
                    showcaseSpeechIndex += 1
                    renderHomeLobbySection()
                }
            }
            topStageRow.addView(avatarView)

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val badgeRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { openCharacterStatusScreen(leader.id) }
            }
            val leaderTopSk = leader.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " ／ $it" else "" }
            badgeRow.addView(TextView(this).apply {
                text = "${leader.partyRoleBadge()} ｜ Lv.${leader.adventurerLevel()} ${leader.race}$leaderTopSk"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
            })
            val leaderAvailGrow = com.example.sw25floating.character.CharacterGrowthEngine.availableAbilityGrowthCount(this, leader)
            if (canGrowLeader || leaderAvailGrow > 0) {
                badgeRow.addView(TextView(this).apply {
                    text = when {
                        canGrowLeader && leaderAvailGrow > 0 -> " 🌟能力成長${leaderAvailGrow}回・▲LvUP可"
                        leaderAvailGrow > 0 -> " 🌟能力成長${leaderAvailGrow}回"
                        else -> " ▲LvUP可"
                    }
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (leaderAvailGrow > 0) colorAmber else colorGreen)
                })
            }
            infoCol.addView(badgeRow)

            infoCol.addView(TextView(this).apply {
                text = leader.characterName
                textSize = 17.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(2), 0, dp(2))
                setOnClickListener { openCharacterStatusScreen(leader.id) }
            })

            infoCol.addView(TextView(this).apply {
                text = "${leader.learnedSkillsCompactSummary(4)} ｜ HP ${leader.maxHp()} / MP ${if (leader.hasNoMp()) "-" else leader.maxMp()}"
                textSize = 11f
                setTextColor(colorSecondary)
                setOnClickListener { openCharacterStatusScreen(leader.id) }
            })

            val miniBtnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6), 0, 0)
            }
            miniBtnRow.addView(TextView(this).apply {
                text = "✏️ ステータス・成長"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener {
                    openCharacterStatusScreen(leader.id)
                }
            })
            if (partyList.size >= 2) {
                miniBtnRow.addView(TextView(this).apply {
                    text = "🔄 キャラ切替"
                    textSize = 10.5f
                    setTextColor(colorAmber)
                    setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dp(6)
                    }
                    setOnClickListener {
                        val curIdx = partyList.indexOfFirst { it.id == leader.id }.coerceAtLeast(0)
                        val nextPc = partyList[(curIdx + 1) % partyList.size]
                        db.setKv(KV_HOME_SHOWCASE_CHAR_ID, nextPc.id)
                        showcaseSpeechIndex = 0
                        renderHomeLobbySection()
                    }
                })
            }
            infoCol.addView(miniBtnRow)
            topStageRow.addView(infoCol)
            containerHomeHeroStage.addView(topStageRow)

            // 中段：RPGセリフ吹き出し（タップで台詞変化）
            val lines = buildShowcaseDialogueLines(leader, curReg?.name ?: "ハーヴェス")
            val activeLine = lines[showcaseSpeechIndex % lines.size]
            containerHomeHeroStage.addView(TextView(this).apply {
                text = "💬 $activeLine"
                textSize = 11.5f
                setLineSpacing(dp(2).toFloat(), 1f)
                setTextColor(Color.parseColor("#E2E8F0"))
                setBackgroundResource(R.drawable.bg_rpg_speech_bubble)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                }
                setOnClickListener {
                    showcaseSpeechIndex += 1
                    renderHomeLobbySection()
                }
            })

            RaxiaWorldRepository.formatPendingCraftBannerText(this)?.let { craftText ->
                containerHomeHeroStage.addView(TextView(this).apply {
                    text = craftText
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FDE68A"))
                    setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(8)
                    }
                    setOnClickListener {
                        RaxiaWorldRepository.showPendingCraftOrdersDialog(this@MainActivity) {
                            reloadCharactersAndPresets()
                        }
                    }
                })
            }

            // 下段：コンパクト編成ミニアイコンバー（ホームを圧迫せず編成状況だけ一目で伝達）
            val stripRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                }
                setOnClickListener { switchBottomTab(TAB_PARTY) }
            }
            partyList.take(5).forEach { member ->
                val isShown = member.id == leader.id
                stripRow.addView(
                    PixelArtIconRenderer.createAvatarImageView(
                        context = this,
                        spriteId = PixelArtIconRenderer.resolveForCharacterSheet(member),
                        sizeDp = 26,
                        bgHex = "#0B1120",
                        borderHex = if (isShown) "#FBBF24" else "#475569"
                    ).apply {
                        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)
                        setOnClickListener {
                            db.setKv(KV_HOME_SHOWCASE_CHAR_ID, member.id)
                            showcaseSpeechIndex = 0
                            renderHomeLobbySection()
                        }
                    }
                )
            }
            stripRow.addView(TextView(this).apply {
                val growNotice = if (anyGrowInParty) "🌟成長可能な仲間あり" else "パーティ ${partyList.size}名編成中"
                text = growNotice
                textSize = 10.5f
                setTypeface(null, if (anyGrowInParty) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (anyGrowInParty) colorGreen else colorSecondary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) }
            })
            stripRow.addView(TextView(this).apply {
                text = "🛡 編成へ ›"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
            })
            containerHomeHeroStage.addView(stripRow)
        }

        // --- 2. メインクエスト／現在地アドベンチャー出撃カード ---
        val activeLocalScenario = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, curRegId)
            ?: ScenarioSaveRepository.listScenariosForRegion(db, curRegId).firstOrNull()
        if (activeLocalScenario != null) {
            val hasProg = ScenarioSaveRepository.hasSavedProgress(this, activeLocalScenario.scenarioId)
            tvHomeQuestEyebrow.text = if (hasProg) "▶ STORY IN PROGRESS ｜ 推奨Lv.${activeLocalScenario.recommendedLv}" else "✦ REGIONAL STORY ｜ 推奨Lv.${activeLocalScenario.recommendedLv}"
            tvHomeQuestTitle.text = activeLocalScenario.title
            tvHomeQuestSub.text = activeLocalScenario.summary
            btnHomeQuestGo.text = if (hasProg) "▶ 冒険の続きから再開する" else "⚔ この物語へ出撃する"
            btnHomeQuestGo.setOnClickListener {
                startActivity(
                    Intent(this, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, activeLocalScenario.scenarioId)
                )
            }
        } else {
            tvHomeQuestEyebrow.text = "🗺 FREE EXPLORATION ｜ ${curReg?.name ?: "アルフレイム大陸"}"
            tvHomeQuestTitle.text = "${curReg?.fullTitle ?: "ラクシアの世界"}を旅する"
            tvHomeQuestSub.text = curReg?.description?.takeIf { it.isNotBlank() }
                ?: "世界地図から近隣都市への移動、ギルド依頼、奈落の魔域討伐、または全公式キャンペーンに挑戦できます。"
            btnHomeQuestGo.text = "📍 現在地の施設・移動を開く"
            btnHomeQuestGo.setOnClickListener {
                switchBottomTab(TAB_TOWN)
            }
        }

        // --- 3. 現在地の店舗サブタイトル ＆ 休息ボタンラベルを現在地に合わせて更新 ---
        val localFacilities = db.loadWorldFacilities(curRegId)
        val localShops = localFacilities.filter { it.facilityType == "shop" }
        val localInn = localFacilities.firstOrNull { it.facilityType == "inn" }
        findViewById<TextView>(R.id.tv_home_shop_sub)?.text = when {
            localShops.isEmpty() -> "この場所に店舗なし(所持品のみ)"
            localShops.size == 1 -> localShops.first().name
            else -> "${localShops.first().name} ほか全${localShops.size}店"
        }
        findViewById<Button>(R.id.btn_home_quick_rest)?.text = if (localInn != null) {
            "🛏 宿屋・酒場で休む"
        } else {
            "⛺ 現在地で野営休息"
        }

        // --- 4. 最近の冒険・日常タイムラインログ（現代的カードデザイン） ---
        val recentLogsBox = findViewById<LinearLayout>(R.id.container_home_recent_logs)
        if (recentLogsBox != null) {
            ModernLogAndDailyLifeUiHelper.renderCompactLogPreviewInto(
                ctx = this,
                container = recentLogsBox,
                maxItems = 3,
                onOpenFullLog = {
                    ModernLogAndDailyLifeUiHelper.showModernAdventureLogBottomSheet(this) {
                        renderHomeLobbySection()
                    }
                }
            )
        }
    }

    private fun buildShowcaseDialogueLines(pc: CharacterSheet, townName: String): List<String> {
        val out = mutableListOf<String>()
        if (pc.swordGracePhrase.isNotBlank()) {
            out.add("「${pc.swordGracePhrase.trim('「', '」')}」")
        }
        if (pc.personalityCreed1.isNotBlank()) {
            val c = listOf(pc.personalityCreed1, pc.personalityCreed2).filter { it.isNotBlank() }.joinToString("・")
            out.add("「俺たちの信条は『$c』。ここ${townName}でも後悔のない冒険をしよう！」")
        }
        when {
            pc.skillLevel("lvBat") > 0 -> out.add("「ステップは軽やかに、刃は鋭く！${townName}の風に乗って華麗に舞い踊ろう！」")
            pc.skillLevel("lvSor") > 0 || pc.skillLevel("lvCon") > 0 -> out.add("「マナの脈動は良好、発動体の調律も万全だ。いつでも出撃できるぞ」")
            pc.skillLevel("lvPri") > 0 -> out.add("「神の御加護があらんことを。傷ついた時はいつでも私を頼ってくれ」")
            else -> out.add("「武具の手入れは済んでいる。さあ、${townName}から新たな冒険へ繰り出そう！」")
        }
        if (canAnySkillLevelUp(pc)) {
            out.add("「経験点が十分に貯まっているようだ！次の戦いへ出る前に技能を伸ばしておかないか？」")
        }
        return out
    }

    // =========================================================================
    // Tab 1: 編成（出撃パーティ ／ 待機ベンチ ／ 同行フェロー）描画
    // =========================================================================
    private fun renderPartyFormationSection() {
        containerPartyMembers.removeAllViews()
        containerStandbyMembers.removeAllViews()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)

        val partyList = savedCharacters.filter { it.inParty }
        val standbyList = savedCharacters.filter { !it.inParty }
        val partyFellows = FellowRepository.loadAll(this).filter { it.inParty }

        subtabPartyActive.text = "出撃 (${partyList.size})"
        subtabPartyStandby.text = "待機 (${standbyList.size})"
        subtabPartyFellows.text = "フェロー (${partyFellows.size})"

        if (partyList.isEmpty()) {
            tvPartySummaryBanner.text = "出撃パーティが未編成です。『作成・募集』タブから新規作成またはスカウトしてください。"
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_result_panel)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            emptyCard.addView(TextView(this).apply {
                text = "✨ パーティメンバーを迎え入れよう"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
            })
            emptyCard.addView(TextView(this).apply {
                text = "酒場のランダム経歴スカウトや公式英雄カタログからワンタップで編成できます。"
                textSize = 11.5f
                setTextColor(colorSecondary)
                setPadding(0, dp(4), 0, dp(10))
            })
            val rowBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowBtns.addView(Button(this).apply {
                text = "✨ 作成・募集へ"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(colorBlue)
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) }
                setOnClickListener { switchBottomTab(TAB_RECRUIT) }
            })
            rowBtns.addView(Button(this).apply {
                text = "⚡ おすすめ4人即編成"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(colorGreen)
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
                setOnClickListener {
                    recruitRecommendedParty(
                        SampleCharacterCatalog.RECOMMENDED_AR_PARTY_IDS,
                        "AR新種族4人パーティ"
                    )
                }
            })
            emptyCard.addView(rowBtns)
            containerPartyMembers.addView(emptyCard)
        } else {
            val frontCount = partyList.count { it.isFrontlinePreferred() }
            val backCount = partyList.size - frontCount
            val totalGold = partyList.sumOf { it.money }
            val bestInit = partyList.maxOf { it.initiative() }
            val bestLore = partyList.maxOf { it.monsterKnowledge() }
            val avgLv = String.format(Locale.JAPAN, "%.1f", partyList.map { it.adventurerLevel() }.average())
            tvPartySummaryBanner.text =
                "平均Lv.$avgLv ｜ 前衛:${frontCount}名・後衛:${backCount}名 ｜ 総資金 ${fmtNum(totalGold)} G\n" +
                    "最高先制: +$bestInit ／ 最高魔物知識: +$bestLore"

            partyList.forEachIndexed { idx, pc ->
                containerPartyMembers.addView(buildCharacterStatusCard(pc, idx + 1, isPartyMember = true))
            }
        }

        if (standbyList.isEmpty()) {
            containerStandbyMembers.addView(TextView(this).apply {
                text = "現在待機ベンチのメンバーはいません。"
                textSize = 12f
                setTextColor(colorSecondary)
                setPadding(dp(8), dp(18), dp(8), dp(18))
            })
        } else {
            standbyList.forEachIndexed { idx, pc ->
                containerStandbyMembers.addView(buildCharacterStatusCard(pc, idx + 1, isPartyMember = false))
            }
        }

        renderPartyFellowsSection()
        switchPartySubTab(activePartySubTab)
    }

    private fun buildCharacterStatusCard(
        pc: CharacterSheet,
        orderNumber: Int,
        isPartyMember: Boolean
    ): View {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        val (eva, def) = pc.primaryDefensePair()
        val remExp = pc.remainingExp()
        val canLevelAnySkill = canAnySkillLevelUp(pc)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { openCharacterStatusScreen(pc.id) }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { openCharacterStatusScreen(pc.id) }
        }
        val roleColor = if (pc.isFrontlinePreferred()) colorRed else colorBlue
        headerRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                sizeDp = 38,
                bgHex = "#0B1120",
                borderHex = if (pc.isFrontlinePreferred()) "#F87171" else "#38BDF8"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
                setOnClickListener { openCharacterStatusScreen(pc.id) }
            }
        )
        headerRow.addView(TextView(this).apply {
            text = pc.partyRoleBadge()
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_stat_cell)
            backgroundTintList = ColorStateList.valueOf(roleColor)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { openCharacterStatusScreen(pc.id) }
        })
        headerRow.addView(TextView(this).apply {
            val prefix = if (isPartyMember) "#$orderNumber " else "[待機] "
            text = "$prefix${pc.characterName}"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openCharacterStatusScreen(pc.id) }
        })
        if (isPartyMember) {
            val isShowcase = db.getKv(KV_HOME_SHOWCASE_CHAR_ID, "") == pc.id
            headerRow.addView(TextView(this).apply {
                text = if (isShowcase) "★看板" else "看板にする"
                textSize = 9.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isShowcase) colorAmber else colorSecondary)
                setPadding(dp(6), dp(2), dp(4), dp(2))
                setOnClickListener {
                    db.setKv(KV_HOME_SHOWCASE_CHAR_ID, pc.id)
                    renderPartyFormationSection()
                    Toast.makeText(this@MainActivity, "ホーム画面の看板キャラを「${pc.characterName}」に設定しました", Toast.LENGTH_SHORT).show()
                }
            })
        }
        card.addView(headerRow)

        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(5))
        }
        val pcTopSk = pc.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " ／ $it" else "" }
        subRow.addView(TextView(this).apply {
            text = "Lv.${pc.adventurerLevel()} ／ ${pc.race}$pcTopSk"
            textSize = 11.5f
            setTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openCharacterStatusScreen(pc.id) }
        })
        val levelUpHint = if (canLevelAnySkill) " ▲成長可" else ""
        subRow.addView(TextView(this).apply {
            text = "💰 ${fmtNum(pc.money)}G ｜ 残EXP ${fmtNum(remExp)}$levelUpHint"
            textSize = 11f
            setTypeface(null, if (canLevelAnySkill) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(
                when {
                    remExp < 0 -> colorRed
                    canLevelAnySkill -> colorGreen
                    else -> colorSecondary
                }
            )
        })
        card.addView(subRow)

        val statStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_stat_cell)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        fun makeStatCell(label: String, valueText: String, accentColor: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 9.5f
                    setTextColor(colorSecondary)
                })
                addView(TextView(this@MainActivity).apply {
                    text = valueText
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(accentColor)
                })
            }
        }

        val mpLabelVal = if (pc.hasNoMp()) "なし" else "${pc.maxMp()}"
        statStrip.addView(makeStatCell("HP", "${pc.maxHp()}", colorGreen))
        statStrip.addView(makeStatCell("MP", mpLabelVal, colorBlue))
        statStrip.addView(makeStatCell("回避 / 防護", "$eva / $def", colorPrimary))
        statStrip.addView(makeStatCell("生抵 / 精抵", "${pc.vitResist()} / ${pc.mndResist()}", colorAmber))
        card.addView(statStrip)

        val opbBadges = mutableListOf<String>()
        if (pc.isVagrant) opbBadges.add("🦅ヴァグランツ")
        if (pc.swordGraceEnabled) {
            opbBadges.add(if (pc.swordGraceAvailable) "✨剣の恩寵:可" else "剣の恩寵:済")
        }
        val availAbilGrow = com.example.sw25floating.character.CharacterGrowthEngine.availableAbilityGrowthCount(this, pc)
        if (availAbilGrow > 0) opbBadges.add("🌟能力成長:${availAbilGrow}回")
        if (canLevelAnySkill) opbBadges.add("⬆️技能LvUP可")
        val learnedSecrets = MartialSchoolCatalog.learnedSecretNames(pc).size
        if (learnedSecrets > 0) opbBadges.add("🥋秘伝:$learnedSecrets")
        val opbLine = if (opbBadges.isNotEmpty()) "\n" + opbBadges.joinToString(" ｜ ") else ""
        card.addView(TextView(this).apply {
            text = "技能: ${pc.learnedSkillsCompactSummary()}\n${pc.primaryActionSummary()}$opbLine"
            textSize = 11f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(colorPrimary)
            setPadding(0, dp(6), 0, dp(6))
        })

        // スッキリ整理した4ボタン行（使用頻度の低い「フロート連動」は除外し、育成・流派・従者・編成切替に集中）
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun makeActionBtn(label: String, textCol: Int, bgCol: Int, weight: Float = 1f, marginEndDp: Int = 4, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 10.5f
                isSingleLine = true
                setTextColor(textCol)
                backgroundTintList = ColorStateList.valueOf(bgCol)
                minWidth = 0
                minHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(0, dp(34), weight).apply { marginEnd = dp(marginEndDp) }
                setOnClickListener { onClick() }
            }
        }

        val hasPendingGrowth = com.example.sw25floating.character.CharacterGrowthEngine.availableAbilityGrowthCount(this, pc) > 0 || canLevelAnySkill
        actionRow.addView(
            makeActionBtn(
                if (hasPendingGrowth) "🌟 詳細・成長!" else "✏️ 詳細・成長",
                Color.WHITE,
                if (hasPendingGrowth) Color.parseColor("#D97706") else colorBlue,
                1.15f
            ) {
                openCharacterStatusScreen(pc.id)
            }
        )
        actionRow.addView(
            makeActionBtn("🥋 流派", colorAmber, colorSurface, 0.85f) {
                MartialSchoolCatalog.showMartialSchoolWorkshopDialog(this, db, pc) {
                    reloadCharactersAndPresets()
                }
            }
        )
        actionRow.addView(
            makeActionBtn("🐎 従者", colorPrimary, colorSurface, 0.85f) {
                startActivity(
                    Intent(this, CharacterActivity::class.java)
                        .putExtra(CharacterActivity.EXTRA_CHAR_ID, pc.id)
                        .putExtra(CharacterActivity.EXTRA_OPEN_TAB, CharacterActivity.TAB_INDEX_COMPANIONS)
                )
            }
        )
        if (isPartyMember) {
            actionRow.addView(
                makeActionBtn("待機へ", colorSecondary, colorSurface, 0.85f, 0) {
                    CharacterRepository.setPartyMembership(this, pc.id, false)
                    reloadCharactersAndPresets()
                    Toast.makeText(this, "「${pc.characterName}」を待機ベンチへ移しました", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            actionRow.addView(
                makeActionBtn("＋出撃", Color.WHITE, colorGreen, 0.85f) {
                    CharacterRepository.setPartyMembership(this, pc.id, true)
                    reloadCharactersAndPresets()
                    Toast.makeText(this, "「${pc.characterName}」を出撃パーティへ編成しました", Toast.LENGTH_SHORT).show()
                }
            )
            actionRow.addView(
                makeActionBtn("削除", colorRed, colorSurface, 0.7f, 0) {
                    confirmDeleteCharacter(pc)
                }
            )
        }
        card.addView(actionRow)
        return card
    }

    private fun confirmDeleteCharacter(pc: CharacterSheet) {
        AlertDialog.Builder(this)
            .setTitle("キャラクター削除")
            .setMessage("「${pc.characterName}」（Lv.${pc.adventurerLevel()} / ${pc.race}）を削除しますか？")
            .setPositiveButton("削除") { _, _ ->
                CharacterRepository.delete(this, pc.id)
                PresetRepository.onCharacterDeleted(this, pc.id)
                reloadCharactersAndPresets()
                Toast.makeText(this, "「${pc.characterName}」を削除しました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // Tab 2: 作成・募集［中央ガチャ枠］— 酒場の運命邂逅ランダムスカウト ＆ 公式英雄カタログ
    // =========================================================================
    private fun rollAndShowTavernDestinyScoutDialog(isLevel4: Boolean) {
        val variants = ArcaneRelicRaceCatalog.ALL_VARIANTS
        val pickedVariant = variants[Random.nextInt(variants.size)]
        val compatTypes = OutlawProfileCatalog.compatibleBuildTypesFor(pickedVariant)
            .ifEmpty { OutlawProfileCatalog.ALL_BUILD_TYPES }
        val pickedBuild = compatTypes[Random.nextInt(compatTypes.size)]
        val isVagrant = Random.nextInt(100) < 35

        val report = OutlawProfileBuilder.generateFullOpbCharacter(
            db = db,
            baseSheet = CharacterSheet(id = UUID.randomUUID().toString(), inParty = true),
            options = OutlawProfileBuilder.BatchBuildOptions(
                isVagrant = isVagrant,
                genderChoice = "ランダム",
                variant = pickedVariant,
                buildType = pickedBuild,
                isLevel4Creation = isLevel4,
                lv4GrowthMode = "dice3",
                autoNameFromTable = true,
                applyOpbLifePath = true,
                applyPersonality = true,
                applySwordGrace = true,
                applyTypeEquipmentPurchase = true
            )
        )
        val pc = report.sheet
        val (eva, def) = pc.primaryDefensePair()
        val rarityStars = when {
            pickedVariant.isRareSpecies -> "★★★ RARE SPECIES"
            isLevel4 -> "★★★ VETERAN ADVENTURER"
            isVagrant -> "★★☆ OUTLAW VAGRANT"
            else -> "★★☆ NEW ADVENTURER"
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2E1065"), Color.parseColor("#1E3A8A"))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#FBBF24"))
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        banner.addView(TextView(this).apply {
            text = "✦ $rarityStars ✦"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
        })

        val heroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        heroRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                sizeDp = 64,
                bgHex = "#090E1A",
                borderHex = "#FBBF24"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
            }
        )
        val heroCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        heroCol.addView(TextView(this).apply {
            text = "${pc.opbCategoryType} ｜ ${if (pc.isVagrant) "ヴァグランツ" else "ギルド冒険者"}"
            textSize = 10.5f
            setTextColor(Color.parseColor("#93C5FD"))
        })
        heroCol.addView(TextView(this).apply {
            text = pc.characterName
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        heroCol.addView(TextView(this).apply {
            text = "Lv.${pc.adventurerLevel()} ${pc.race}（${pc.gender} / ${pc.age}）"
            textSize = 11.5f
            setTextColor(Color.parseColor("#E2E8F0"))
        })
        heroRow.addView(heroCol)
        banner.addView(heroRow)

        if (pc.swordGracePhrase.isNotBlank()) {
            banner.addView(TextView(this).apply {
                text = "💬 「${pc.swordGracePhrase.trim('「', '」')}」"
                textSize = 11.5f
                setTextColor(Color.parseColor("#FEF3C7"))
                setPadding(0, dp(4), 0, 0)
            })
        }
        root.addView(banner)

        val summaryText = buildString {
            appendLine("【能力値】器${pc.dex()}(+${pc.dexB()}) 敏${pc.agi()}(+${pc.agiB()}) 筋${pc.str()}(+${pc.strB()}) 生${pc.vit()}(+${pc.vitB()}) 知${pc.intel()}(+${pc.intB()}) 精${pc.mnd()}(+${pc.mndB()})")
            appendLine("【戦闘値】HP ${pc.maxHp()} ／ MP ${if (pc.hasNoMp()) "なし" else pc.maxMp()} ／ 回避 $eva ／ 防護 $def")
            appendLine("【技能】${pc.learnedSkillsCompactSummary(6)}")
            appendLine("【戦闘特技】${pc.effectiveCombatFeats().joinToString("、")}")
            appendLine("【初期武具】${pc.primaryActionSummary()}")
            appendLine("\n【D66経歴プロファイル】")
            appendLine("・幼少期: ${pc.opbChildhood}")
            appendLine("・少年期: ${pc.opbAdolescence}")
            appendLine("・青年期: ${pc.opbYoungAdult}")
            appendLine("・冒険の理由: ${pc.opbReason}")
            append("・信条: ${listOf(pc.personalityCreed1, pc.personalityCreed2).filter { it.isNotBlank() }.joinToString("／")}")
        }
        root.addView(TextView(this).apply {
            text = summaryText
            textSize = 11.2f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            setPadding(dp(2), dp(10), dp(2), dp(4))
        })

        AlertDialog.Builder(this)
            .setTitle("🎲 酒場の運命邂逅スカウト")
            .setView(ScrollView(this).apply { addView(root) })
            .setPositiveButton("✨ パーティに迎え入れる") { _, _ ->
                CharacterRepository.upsert(this, pc.copy(inParty = true))
                PresetRepository.onCharacterSaved(this, pc)
                db.setKv(KV_HOME_SHOWCASE_CHAR_ID, pc.id)
                reloadCharactersAndPresets()
                Toast.makeText(this, "🎉 「${pc.characterName}」がパーティに加入しました！", Toast.LENGTH_LONG).show()
            }
            .setNeutralButton("🔄 別の冒険者を探す") { _, _ ->
                rollAndShowTavernDestinyScoutDialog(isLevel4)
            }
            .setNegativeButton("見送る", null)
            .show()
    }

    private fun recruitRecommendedParty(ids: List<String>, partyTitle: String) {
        val templates = ids.mapNotNull { id ->
            SampleCharacterCatalog.ALL_SAMPLES.firstOrNull { it.sampleId == id }
        }
        if (templates.isEmpty()) return
        val names = templates.joinToString("\n") { "・${it.title}（${it.sheet.race}）" }
        AlertDialog.Builder(this)
            .setTitle("⚡ $partyTitle を編成")
            .setMessage("以下のサンプルキャラクター4名を複製して現在のパーティへ追加しますか？\n\n$names")
            .setPositiveButton("一括加入して編成を確認") { _, _ ->
                templates.forEach { t -> SampleCharacterCatalog.instantiateToParty(this, t) }
                reloadCharactersAndPresets()
                switchBottomTab(TAB_PARTY)
                Toast.makeText(this, "$partyTitle（4名）をパーティへ追加しました！", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun renderSampleCatalogSection() {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        tvSampleCatalogTitle.text = "📚 公式サンプル英雄スカウト（全${SampleCharacterCatalog.ALL_SAMPLES.size}種）"

        containerSampleSeriesChips.removeAllViews()
        SampleCharacterCatalog.SeriesFilter.values().forEach { sf ->
            val cnt = SampleCharacterCatalog.filterSamples(SampleCharacterCatalog.RoleFilter.ALL, sf, "").size
            val selected = sf == selectedSampleSeries
            containerSampleSeriesChips.addView(TextView(this).apply {
                text = "${sf.label}($cnt)"
                textSize = 11f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else colorSecondary)
                setBackgroundResource(if (selected) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
                if (selected) setBackgroundColor(colorBlue)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener {
                    selectedSampleSeries = sf
                    renderSampleCatalogSection()
                }
            })
        }

        containerSampleRoleChips.removeAllViews()
        SampleCharacterCatalog.RoleFilter.values().forEach { rf ->
            val selected = rf == selectedSampleRole
            containerSampleRoleChips.addView(TextView(this).apply {
                text = rf.label
                textSize = 10.5f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else colorSecondary)
                setBackgroundResource(if (selected) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
                if (selected) setBackgroundColor(colorGreen)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener {
                    selectedSampleRole = rf
                    renderSampleCatalogSection()
                }
            })
        }

        containerSampleCatalog.removeAllViews()
        val matchedSamples = SampleCharacterCatalog.filterSamples(selectedSampleRole, selectedSampleSeries, sampleSearchQuery)
        val recruitedCounts = savedCharacters.filter { it.inParty && it.sampleOriginId.isNotBlank() }
            .groupingBy { it.sampleOriginId }
            .eachCount()

        if (matchedSamples.isEmpty()) {
            containerSampleCatalog.addView(TextView(this).apply {
                text = "条件に一致するサンプルキャラクターがありません"
                textSize = 12f
                setTextColor(colorSecondary)
                setPadding(dp(8), dp(16), dp(8), dp(16))
            })
            return
        }

        matchedSamples.forEach { tpl ->
            val s = tpl.sheet
            val (eva, def) = s.primaryDefensePair()
            val mpVal = if (s.hasNoMp()) "なし" else "${s.maxMp()}"
            val joinedCount = recruitedCounts[tpl.sampleId] ?: 0

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }

            val hRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { showSampleDetailDialog(tpl) }
            }
            hRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = this,
                    spriteId = PixelArtIconRenderer.resolveForCharacterSheet(s),
                    sizeDp = 34,
                    bgHex = "#0B1120",
                    borderHex = "#60A5FA"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
                }
            )
            hRow.addView(TextView(this).apply {
                text = tpl.title
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val joinedTag = if (joinedCount > 0) " [加入中×$joinedCount]" else ""
            hRow.addView(TextView(this).apply {
                text = "[${tpl.seriesFilter.label}]$joinedTag"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (joinedCount > 0) colorGreen else colorAmber)
            })
            card.addView(hRow)

            card.addView(TextView(this).apply {
                text = tpl.catchphrase
                textSize = 11f
                setTextColor(colorAmber)
                setPadding(0, dp(2), 0, dp(4))
            })

            card.addView(TextView(this).apply {
                text = "Lv.${s.adventurerLevel()} ${s.race} ｜ HP ${s.maxHp()} / MP $mpVal / 回避 $eva / 防護 $def\n" +
                    "技能: ${s.learnedSkillsCompactSummary()} ｜ ${s.primaryActionSummary()}"
                textSize = 11f
                setLineSpacing(dp(2).toFloat(), 1f)
                setTextColor(colorSecondary)
                setPadding(0, 0, 0, dp(7))
            })

            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(Button(this).apply {
                text = "🔍 詳細ステータス"
                textSize = 11f
                setTextColor(colorPrimary)
                backgroundTintList = ColorStateList.valueOf(colorSurface)
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) }
                setOnClickListener { showSampleDetailDialog(tpl) }
            })
            btnRow.addView(Button(this).apply {
                text = "＋ スカウト加入"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(colorGreen)
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1.25f)
                setOnClickListener { promptAddSampleToParty(tpl) }
            })
            card.addView(btnRow)
            containerSampleCatalog.addView(card)
        }
    }

    private fun showSampleDetailDialog(tpl: SampleCharacterCatalog.SampleCharacterTemplate) {
        val s = tpl.sheet
        val (eva, def) = s.primaryDefensePair()
        val mpVal = if (s.hasNoMp()) "なし（マナ不干渉）" else "${s.maxMp()}"
        val feats = s.effectiveCombatFeats().joinToString("、").ifBlank { "なし" }
        val arts = s.artSlots.entries.flatMap { (k, list) -> list.map { "[$k] $it" } }.joinToString("、").ifBlank { "なし" }
        val armors = s.armors.filter { it.name.isNotBlank() }.joinToString(" / ") { "${it.name}(防${it.defPoint})" }.ifBlank { "なし" }
        val accs = s.accessories.filter { it.name.isNotBlank() }.joinToString(" / ") { "${it.slot}:${it.name}" }.ifBlank { "なし" }

        val detail = buildString {
            val sampleTopSk = s.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " / 最高技能:$it" else "" }
            append("種族: ${s.race} （穢れ:${s.sin}$sampleTopSk）\n")
            if (s.faith.isNotBlank()) append("信仰: ${s.faith}\n")
            append("種族特徴: ${s.raceAbility}\n\n")
            append("【能力値】\n")
            append("器用:${s.dex()}(+${s.dexB()}) / 敏捷:${s.agi()}(+${s.agiB()}) / 筋力:${s.str()}(+${s.strB()})\n")
            append("生命:${s.vit()}(+${s.vitB()}) / 知力:${s.intel()}(+${s.intB()}) / 精神:${s.mnd()}(+${s.mndB()})\n\n")
            append("【戦闘値】\n")
            append("HP: ${s.maxHp()}  ｜  MP: $mpVal\n")
            append("回避: $eva  ｜  防護点: $def  ｜  生命抵抗: ${s.vitResist()}  ｜  精神抵抗: ${s.mndResist()}\n")
            append("先制力: +${s.initiative()}  ｜  魔物知識: +${s.monsterKnowledge()}  ｜  通常移動: ${s.moveSpeed()}m\n\n")
            append("【技能】 ${s.learnedSkillsCompactSummary(10)}\n")
            append("【戦闘特技】 $feats\n")
            if (arts != "なし") append("【練技・呪歌・賦術・騎芸・鼓咆・相域】 $arts\n")
            append("\n【装備・所持品】\n")
            append("武器: ${s.primaryActionSummary()}\n")
            append("防具: $armors\n")
            append("装飾品: $accs\n")
            append("所持品: ${s.itemsText} （残所持金: ${s.money}G）")
        }

        AlertDialog.Builder(this)
            .setTitle("📚 ${tpl.title}")
            .setMessage(detail)
            .setPositiveButton("＋ パーティに加える") { _, _ ->
                promptAddSampleToParty(tpl)
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun promptAddSampleToParty(tpl: SampleCharacterCatalog.SampleCharacterTemplate) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(4))
        }
        box.addView(TextView(this).apply {
            text = "キャラクター名を自由に変更してパーティへ追加できます。"
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
        })
        val etCustomName = EditText(this).apply {
            setText(tpl.title)
            hint = tpl.title
            setSingleLine(true)
        }
        box.addView(etCustomName)

        AlertDialog.Builder(this)
            .setTitle("「${tpl.title}」をスカウト")
            .setView(box)
            .setPositiveButton("パーティに加入") { _, _ ->
                val typed = etCustomName.text.toString().trim().takeIf { it.isNotEmpty() && it != tpl.title }
                val created = SampleCharacterCatalog.instantiateToParty(this, tpl, typed)
                reloadCharactersAndPresets()
                Toast.makeText(this, "「${created.characterName}」をパーティに加えました！", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("加入して編成画面へ") { _, _ ->
                val typed = etCustomName.text.toString().trim().takeIf { it.isNotEmpty() && it != tpl.title }
                val created = SampleCharacterCatalog.instantiateToParty(this, tpl, typed)
                reloadCharactersAndPresets()
                switchBottomTab(TAB_PARTY)
                Toast.makeText(this, "「${created.characterName}」がパーティに参加しました！", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // Tab 3: 出撃（全公式キャンペーン・シナリオ一覧カード）描画
    // =========================================================================
    private data class CampaignHubEntry(
        val icon: String,
        val title: String,
        val lvBadge: String,
        val summary: String,
        val scenarioIds: List<Pair<String, String>> // scenarioId to subLabel
    )

    private fun renderCampaignQuestHubSection() {
        containerCampaignBanners.removeAllViews()
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)

        val entries = listOf(
            CampaignHubEntry(
                "🎭", "マカジャハットの闇（ブルライト博物誌）", "Lv.5",
                "“大舞台”マカジャハット全10拠点×8日間シティ捜査・砂鷲団アナベル同行・国立劇場密談盗聴＆ゼアネモライダー洋上決戦",
                listOf(ScenarioSaveRepository.BURLIGHT_MAKAJAHAT_DARKNESS_ID to "公式シティアドベンチャー本編")
            ),
            CampaignHubEntry(
                "🏟", "アルフレイムの闘技場（バトルマスタリー）", "Lv.2〜15",
                "AL算出・栄光点＆全7ランク・D66街角・交流NPC4名・戦場レギュレーション5種・栄光品24種",
                listOf(BattleMasteryArenaEngine.SCENARIO_ID to "公式フル興行モード")
            ),
            CampaignHubEntry(
                "🦅", "グリフォンロード ―黄金のキャラバン―", "Lv.1〜7",
                "オーレルム全18拠点・OP＋全12話＋マルチED・プラトーン編成・黄金呪刻術",
                listOf(ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID to "OP〜最終話キャンペーン")
            ),
            CampaignHubEntry(
                "🎓", "魔導の学府ユーシズ（全3モード）", "Lv.1〜6",
                "『七色のマナ』授業・学園生活ランダム表・公式シナリオ①②＆シナリオソース4篇",
                listOf(
                    ScenarioSaveRepository.YUSHIZ_S1_ID to "① 知られざる天地使いの野望(Lv3〜4)",
                    ScenarioSaveRepository.YUSHIZ_S2_ID to "② 自由の名の下に(Lv4〜5)",
                    ScenarioSaveRepository.YUSHIZ_S3_ID to "③ 授業判定＆シナリオソース全4篇"
                )
            ),
            CampaignHubEntry(
                "🌟", "星座の町サイレックオード（全3モード）", "Lv.1〜7",
                "第136支道区地下遺跡・浮遊列岩12星ゴンドラ＆滑空チェイス・シナリオソース4篇",
                listOf(
                    ScenarioSaveRepository.CYREKODE_S1_ID to "① ガザトオリコに消える(Lv1〜2)",
                    ScenarioSaveRepository.CYREKODE_S2_ID to "② サイレックオードを飛ぶ(Lv2〜3)",
                    ScenarioSaveRepository.CYREKODE_S3_ID to "③ シナリオソース全4篇(Lv2〜7)"
                )
            ),
            CampaignHubEntry(
                "🏙", "悪徳の都ヴァイスシティ ―悪徳の贄―", "Lv.2〜7",
                "全36街区D66配置オープンシティ・4大実力者・魔神化・全3導入＆3マルチED",
                listOf(ScenarioSaveRepository.VICE_CITY_SCENARIO_ID to "ヴァイスシティ本編")
            ),
            CampaignHubEntry(
                "🐺", "デモンズライン ―追憶の守人―", "Lv.3〜12",
                "コルガナ北西8都市＆8探索エリア・5人の守人フェロー＆遺品20種・防衛決戦",
                listOf(ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID to "デモンズライン本編")
            ),
            CampaignHubEntry(
                "🚂", "鉄道の都キングスフォール（全2篇）", "Lv.1〜4",
                "15分刻み環城線捜査『ラブソングの行方』＆全20エリア『地下鉄遺跡にて……』",
                listOf(
                    ScenarioSaveRepository.KINGSFALL_S1_ID to "① ラブソングの行方(Lv1〜2)",
                    ScenarioSaveRepository.KINGSFALL_S2_ID to "② 地下鉄遺跡にて……(Lv3〜4)"
                )
            ),
            CampaignHubEntry(
                "⚔", "冒険の国グランゼール（全2篇）", "Lv.2〜4",
                "全18エリア迷宮『魔剣の迷宮〈欠片喰らい〉』＆都市捜査『夜の目を追え』",
                listOf(
                    ScenarioSaveRepository.SCENARIO_1_ID to "① 魔剣の迷宮〈欠片喰らい〉(Lv2〜3)",
                    ScenarioSaveRepository.SCENARIO_2_ID to "② 夜の目を追え(Lv4)"
                )
            )
        )

        for (entry in entries) {
            val anyInProgress = entry.scenarioIds.any { (sid, _) ->
                ScenarioSaveRepository.hasSavedProgress(this, sid) && !ScenarioSaveRepository.loadState(this, sid).isCompleted
            }
            val allCompleted = entry.scenarioIds.all { (sid, _) ->
                ScenarioSaveRepository.hasSavedProgress(this, sid) && ScenarioSaveRepository.loadState(this, sid).isCompleted
            }
            val statusLabel = when {
                anyInProgress -> "▶ 進行中"
                allCompleted -> "✅ クリア済"
                else -> "推奨${entry.lvBadge}"
            }
            val statusCol = when {
                anyInProgress -> colorAmber
                allCompleted -> colorGreen
                else -> Color.parseColor("#7DD3FC")
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(13), dp(11), dp(13), dp(11))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    if (entry.scenarioIds.size == 1) {
                        startActivity(
                            Intent(this@MainActivity, GmScenarioActivity::class.java)
                                .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioIds.first().first)
                        )
                    } else {
                        val opts = entry.scenarioIds.map { (sid, lbl) ->
                            val st = when {
                                !ScenarioSaveRepository.hasSavedProgress(this@MainActivity, sid) -> "[未開始]"
                                ScenarioSaveRepository.loadState(this@MainActivity, sid).isCompleted -> "[クリア済]"
                                else -> "[進行中]"
                            }
                            "$lbl $st"
                        }.toTypedArray()
                        StyledChoiceDialog.show(
                            ctx = this@MainActivity,
                            icon = entry.icon,
                            title = entry.title,
                            items = opts
                        ) { idx ->
                            val pickedSid = entry.scenarioIds.getOrNull(idx)?.first ?: return@show
                            startActivity(
                                Intent(this@MainActivity, GmScenarioActivity::class.java)
                                    .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, pickedSid)
                            )
                        }
                    }
                }
            }

            val headRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headRow.addView(TextView(this).apply {
                text = "${entry.icon} ${entry.title}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            headRow.addView(TextView(this).apply {
                text = statusLabel
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(statusCol)
            })
            card.addView(headRow)

            card.addView(TextView(this).apply {
                text = entry.summary
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(0, dp(3), 0, 0)
            })
            containerCampaignBanners.addView(card)
        }
    }

    // =========================================================================
    // Tab 4 内部: フローティング権限・6枠プリセット・テスト計算・MOD管理（機能100%保持）
    // =========================================================================
    private fun setupToolsAndPresetsActions() {
        etRating.setText(db.getKv(PresetRepository.KEY_LAST_K, "20"))
        etCrit.setText(db.getKv(PresetRepository.KEY_LAST_C, "10"))
        etDb.setText(db.getKv(PresetRepository.KEY_LAST_DB, "0"))

        spLinkedCharacter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isUpdatingCharSpinner) return
                val picked = savedCharacters.getOrNull(position) ?: return
                if (picked.id != PresetRepository.getLinkedCharacterId(this@MainActivity)) {
                    presets = PresetRepository.switchLinkedCharacter(this@MainActivity, picked.id)
                    activeSlot = PresetRepository.getActiveSlot(this@MainActivity)
                    applyPresetToTestInputs(presets.getOrNull(activeSlot))
                    refreshPresetUi()
                    Toast.makeText(
                        this@MainActivity,
                        "プリセット連動先を「${picked.characterName}」に切り替えました",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnSyncCharPresets.setOnClickListener {
            val sheet = currentLinkedSheet()
            if (sheet == null) {
                Toast.makeText(this, "先にキャラクターを作成またはスカウトしてください", Toast.LENGTH_SHORT).show()
                switchBottomTab(TAB_RECRUIT)
                return@setOnClickListener
            }
            presets = PresetRepository.syncAllSlotsFromCharacter(this, sheet, notify = true)
            activeSlot = PresetRepository.getActiveSlot(this)
            applyPresetToTestInputs(presets.getOrNull(activeSlot))
            refreshPresetUi()
            Toast.makeText(this, "「${sheet.characterName}」の装備・魔法をプリセットに一括同期しました", Toast.LENGTH_SHORT).show()
        }

        presetButtons.forEachIndexed { index, button ->
            button.setOnClickListener {
                activeSlot = index
                PresetRepository.setActiveSlot(this, index)
                val preset = presets[index]
                if (!preset.isEmpty) {
                    applyPresetToTestInputs(preset)
                }
                PresetRepository.notifyPresetsChanged(this)
                refreshPresetUi()
            }
        }

        btnPresetSave.setOnClickListener { showAssignFromCharacterDialog() }
        btnPresetBuff.setOnClickListener { showPresetBuffDialog() }
        btnPresetRename.setOnClickListener { showRenameDialog(activeSlot) }
        btnPresetDelete.setOnClickListener {
            val target = presets[activeSlot]
            if (target.isEmpty) {
                Toast.makeText(this, "この枠はすでに空です", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AlertDialog.Builder(this)
                .setTitle("プリセット枠クリア")
                .setMessage("枠${activeSlot + 1}「${target.displayTitle()}」をクリアしますか？")
                .setPositiveButton("削除") { _, _ ->
                    presets = PresetRepository.deleteSlot(this, activeSlot)
                    refreshPresetUi()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        }

        btnOverlayPermission.setOnClickListener { openOverlayPermissionSettings() }
        btnStartFloating.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "先に「他のアプリの上に表示」を許可してください", Toast.LENGTH_SHORT).show()
                openOverlayPermissionSettings()
                return@setOnClickListener
            }
            saveInputs()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startOverlayService()
            }
        }
        btnStopFloating.setOnClickListener {
            stopService(Intent(this, FloatingCalcService::class.java))
            Toast.makeText(this, "フロート表示を終了しました", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_manage_packs).setOnClickListener {
            showDataPackDialog()
        }
        btnCalc.setOnClickListener { runCalculation() }
    }

    private fun currentLinkedSheet(): CharacterSheet? {
        val linkedId = PresetRepository.getLinkedCharacterId(this)
        return savedCharacters.firstOrNull { it.id == linkedId }
            ?: savedCharacters.firstOrNull { it.inParty }
            ?: savedCharacters.firstOrNull()
    }

    private fun reloadCharactersAndPresets() {
        savedCharacters = CharacterRepository.loadAll(this)
        presets = PresetRepository.ensureCharacterLinked(this)
        activeSlot = PresetRepository.getActiveSlot(this)

        isUpdatingCharSpinner = true
        try {
            if (savedCharacters.isEmpty()) {
                spLinkedCharacter.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    listOf("（キャラクター未作成）")
                )
            } else {
                val labels = savedCharacters.map { c ->
                    val tag = if (c.inParty) "[PT]" else "[待機]"
                    "$tag ${c.characterName}（Lv.${c.adventurerLevel()} / ${c.race}）"
                }
                spLinkedCharacter.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    labels
                )
                val linkedId = PresetRepository.getLinkedCharacterId(this)
                val idx = savedCharacters.indexOfFirst { it.id == linkedId }.takeIf { it >= 0 } ?: 0
                spLinkedCharacter.setSelection(idx)
            }
        } finally {
            isUpdatingCharSpinner = false
        }

        val current = presets.getOrNull(activeSlot)
        if (current != null && !current.isEmpty) {
            applyPresetToTestInputs(current)
        }
        refreshPresetUi()
        updateTopHudBar()
        findViewById<TextView>(R.id.tv_menu_backup_summary)?.text =
            AdventureBackupManager.buildCurrentSaveQuickSummary(this)
        renderHomeLobbySection()
        renderPartyFormationSection()
        if (activeBottomTab == TAB_TOWN) renderCurrentTownTabSection()
        if (activeBottomTab == TAB_RECRUIT) renderSampleCatalogSection()
        if (activeBottomTab == TAB_QUEST) renderCampaignQuestHubSection()
    }

    private fun applyPresetToTestInputs(preset: CalcPreset?) {
        if (preset == null || preset.isEmpty) return
        etRating.setText(preset.effectiveK().toString())
        etCrit.setText(preset.effectiveCritical().toString())
        etDb.setText(preset.effectiveDb().toString())
        saveInputs()
    }

    private fun refreshPresetUi() {
        presets.forEachIndexed { index, preset ->
            val btn = presetButtons[index]
            btn.text = preset.displayTitle()
            val bgColor = if (index == activeSlot) {
                ContextCompat.getColor(this, R.color.accent_blue)
            } else {
                ContextCompat.getColor(this, R.color.surface_input)
            }
            btn.setBackgroundColor(bgColor)
            btn.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (index == activeSlot || !preset.isEmpty) R.color.text_primary else R.color.text_secondary
                )
            )
        }
        val current = presets.getOrNull(activeSlot)
        val linkedChar = currentLinkedSheet()
        tvSelectedPreset.text = if (current == null || current.isEmpty) {
            val charHint = linkedChar?.let { "（連動PC: ${it.characterName} ／「装備割当」で登録）" } ?: "（未保存）"
            "選択中: 枠${activeSlot + 1} $charHint"
        } else {
            val cStr = if (current.effectiveCritical() >= 13) "Cなし(13)" else "@${current.effectiveCritical()}"
            val dbVal = current.effectiveDb()
            val dbStr = if (dbVal >= 0) "db+$dbVal" else "db$dbVal"
            val hitPart = if (current.isCharacterLinked()) {
                "${current.hitLabel()}+${current.effectiveHit()} | "
            } else ""
            val buffs = current.modifiers.filter { it.enabled }.joinToString(",") { it.name.substringBefore(" ") }
            val buffText = if (buffs.isBlank()) "" else " [$buffs]"
            "選択中: ${current.displayTitle()}  [${hitPart}k${current.effectiveK()} $cStr $dbStr]$buffText"
        }
    }

    private fun showAssignFromCharacterDialog() {
        val sheet = currentLinkedSheet()
        if (sheet == null) {
            AlertDialog.Builder(this)
                .setTitle("連動キャラクターが未作成です")
                .setMessage("パーティにキャラクターを作成またはサンプル群から追加すると、装備武器や攻撃魔法がプリセットと自動連動します。")
                .setPositiveButton("作成・募集を開く") { _, _ -> switchBottomTab(TAB_RECRUIT) }
                .setNeutralButton("手動数値を登録") { _, _ -> saveManualTestValuesToActiveSlot() }
                .setNegativeButton("キャンセル", null)
                .show()
            return
        }

        val options = PresetRepository.buildAttackOptionsForCharacter(this, sheet)
        if (options.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("「${sheet.characterName}」の割当候補がありません")
                .setMessage("キャラクターシートに武器または威力のある魔法が登録されていません。")
                .setPositiveButton("キャラ編集を開く") { _, _ ->
                    startActivity(Intent(this, CharacterActivity::class.java).putExtra(CharacterActivity.EXTRA_CHAR_ID, sheet.id))
                }
                .setNeutralButton("手動数値を登録") { _, _ -> saveManualTestValuesToActiveSlot() }
                .setNegativeButton("キャンセル", null)
                .show()
            return
        }

        val labels = options.map { it.detailLabel }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("枠${activeSlot + 1}に「${sheet.characterName}」の装備・魔法を割当")
            .setItems(labels) { _, which ->
                val picked = options[which]
                presets = PresetRepository.assignAttackOptionToSlot(this, activeSlot, sheet, picked)
                applyPresetToTestInputs(presets.getOrNull(activeSlot))
                refreshPresetUi()
                Toast.makeText(this, "枠${activeSlot + 1}に「${picked.title}」を連動登録しました", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("手動数値(下欄)で登録") { _, _ -> saveManualTestValuesToActiveSlot() }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun saveManualTestValuesToActiveSlot() {
        val k = etRating.text.toString().toIntOrNull()
        val c = etCrit.text.toString().toIntOrNull()
        val dbVal = etDb.text.toString().toIntOrNull()
        if (k == null || c == null || dbVal == null) {
            Toast.makeText(this, "テスト計算欄の数値を正しく入力してください", Toast.LENGTH_SHORT).show()
            return
        }
        val existing = presets[activeSlot]
        val defaultTitle = if (existing.isEmpty) "手動(k$k)" else existing.displayTitle()
        presets = PresetRepository.saveSlot(
            context = this,
            slot = activeSlot,
            name = defaultTitle,
            baseK = k,
            baseCritical = c,
            baseDb = dbVal,
            modifiers = existing.modifiers
        )
        saveInputs()
        refreshPresetUi()
        Toast.makeText(this, "枠${activeSlot + 1}に手動数値(k$k @$c db$dbVal)を登録しました", Toast.LENGTH_SHORT).show()
    }

    private fun showPresetBuffDialog() {
        val current = presets[activeSlot]
        if (current.isEmpty) {
            Toast.makeText(this, "先に「装備割当」で武器または魔法を枠に割り当ててください", Toast.LENGTH_SHORT).show()
            return
        }

        val sheet = currentLinkedSheet()
        val maxMagPower = sheet?.let { s ->
            CharacterSheet.MAGIC_SKILL_KEYS
                .filter { s.skillLevel(it) > 0 }
                .maxOfOrNull { s.magicPower(it) } ?: 0
        } ?: 0

        val candidates = mutableListOf(
            StatModifier("全力攻撃Ⅰ (db+4)", "db", 4),
            StatModifier("全力攻撃Ⅱ (db+12)", "db", 12),
            StatModifier("全力攻撃Ⅲ (db+20)", "db", 20),
            StatModifier("必殺攻撃 (C-1)", "crit", -1)
        )
        if (maxMagPower > 0) {
            candidates.add(StatModifier("魔力撃 (db+$maxMagPower)", "db", maxMagPower))
        }
        candidates.addAll(
            listOf(
                StatModifier("黒炎の遣い手 (db+3)", "db", 3),
                StatModifier("マッスルベアー (db+2)", "db", 2),
                StatModifier("エンチャント・ウェポン (db+1)", "db", 1),
                StatModifier("バークメイル／鼓咆攻撃+2 (db+2)", "db", 2),
                StatModifier("クリティカル・レイ (C-1)", "crit", -1)
            )
        )

        val checked = candidates.map { cand ->
            current.modifiers.any {
                it.enabled && (it.name == cand.name || (cand.name.startsWith("魔力撃") && it.name.startsWith("魔力撃")))
            }
        }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("枠${activeSlot + 1}「${current.displayTitle()}」のバフ補正")
            .setMultiChoiceItems(candidates.map { it.name }.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("適用") { _, _ ->
                val activeMods = candidates.filterIndexed { i, _ -> checked[i] }
                presets = PresetRepository.updateSlotModifiers(this, activeSlot, activeMods)
                applyPresetToTestInputs(presets.getOrNull(activeSlot))
                refreshPresetUi()
            }
            .setNeutralButton("すべて解除") { _, _ ->
                presets = PresetRepository.updateSlotModifiers(this, activeSlot, emptyList())
                applyPresetToTestInputs(presets.getOrNull(activeSlot))
                refreshPresetUi()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showRenameDialog(slot: Int) {
        val current = presets[slot]
        val input = EditText(this).apply {
            setText(if (current.isEmpty) "" else current.name)
            hint = "空欄で自動名に戻す（例: ロングソード）"
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle("枠${slot + 1}の名前変更")
            .setView(input)
            .setPositiveButton("決定") { _, _ ->
                presets = PresetRepository.renameSlot(this, slot, input.text.toString())
                refreshPresetUi()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showDataPackDialog() {
        val packs = db.listDataPacks()
        val lines = packs.map {
            val tag = if (it.isMaster) "[標準]" else "[MOD]"
            "$tag ${it.name} v${it.version} (${it.packId})"
        }
        val msg = (if (lines.isEmpty()) "パックなし" else lines.joinToString("\n")) +
            "\n\n※MODパックJSONで武器・防具・装飾品・消耗品・魔物・地域・店舗を自由に追加できます。"
        AlertDialog.Builder(this)
            .setTitle("MOD・拡張データパック管理 (${packs.size}件)")
            .setMessage(msg)
            .setPositiveButton("MOD JSONを追加") { _, _ ->
                importPackLauncher.launch(arrayOf("application/json", "text/*"))
            }
            .setNeutralButton("サンプルJSON出力") { _, _ ->
                exportModSampleLauncher.launch("sw25_mod_sample.json")
            }
            .setNegativeButton("MOD削除 / 閉じる") { _, _ ->
                val custom = packs.filter { !it.isMaster }
                if (custom.isNotEmpty()) {
                    StyledChoiceDialog.Builder(this)
                        .setTitle("削除するMODパックを選択")
                        .setItems(custom.map { "${it.name} (${it.packId})" }.toTypedArray()) { _, idx ->
                            DataPackImporter.deletePack(db, custom[idx].packId)
                            Toast.makeText(this, "「${custom[idx].name}」を削除しました", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("キャンセル", null)
                        .show()
                }
            }
            .show()
    }

    private fun updatePermissionStatus() {
        val granted = Settings.canDrawOverlays(this)
        if (granted) {
            tvPermissionStatus.text = "他のアプリの上に表示：許可済み"
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
            btnOverlayPermission.text = "権限設定を開く"
            tvFloatingCompactHint.text = "状態: オーバーレイ許可済 ｜ 6枠プリセット＆威力表テスト計算"
        } else {
            tvPermissionStatus.text = "他のアプリの上に表示：未許可"
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
            btnOverlayPermission.text = "オーバーレイ権限を許可する"
            tvFloatingCompactHint.text = "オーバーレイ表示・6枠プリセット・威力表テスト計算"
        }
    }

    private fun openOverlayPermissionSettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun startOverlayService() {
        ContextCompat.startForegroundService(this, Intent(this, FloatingCalcService::class.java))
        Toast.makeText(this, "フロート表示を開始しました", Toast.LENGTH_SHORT).show()
    }

    private fun saveInputs() {
        db.setKv(PresetRepository.KEY_LAST_K, etRating.text.toString())
        db.setKv(PresetRepository.KEY_LAST_C, etCrit.text.toString())
        db.setKv(PresetRepository.KEY_LAST_DB, etDb.text.toString())
    }

    private fun runCalculation() {
        val k = etRating.text.toString().toIntOrNull()
        val c = etCrit.text.toString().toIntOrNull()
        val dbVal = etDb.text.toString().toIntOrNull()
        if (k == null || c == null || dbVal == null) {
            tvResult.text = "数値を入力してください"
            tvDetail.text = ""
            return
        }
        try {
            saveInputs()
            val result = calculator.calculate(k, c, dbVal)
            tvResult.text = result.formatOutput()

            val activePreset = presets.getOrNull(activeSlot)
            val hitPrefix = if (activePreset != null &&
                activePreset.isCharacterLinked() &&
                activePreset.effectiveK() == k &&
                activePreset.effectiveCritical() == c &&
                activePreset.effectiveDb() == dbVal
            ) {
                "【${activePreset.displayTitle()} / ${activePreset.hitLabel()}基準:+${activePreset.effectiveHit()}】 "
            } else ""
            tvDetail.text = "${hitPrefix}内訳: ${result.formatDetailLine()}"
        } catch (e: IllegalArgumentException) {
            tvResult.text = e.message ?: "入力値エラー"
            tvDetail.text = ""
        }
    }

    // =========================================================================
    // 同行フェロー編成・PCからの生成・サンプルフェロー追加・行動表編集
    // =========================================================================
    private fun renderPartyFellowsSection() {
        if (!::containerPartyFellows.isInitialized) return
        containerPartyFellows.removeAllViews()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        val allFellows = FellowRepository.loadAll(this)
        val partyFellows = allFellows.filter { it.inParty }
        val standbyFellows = allFellows.filter { !it.inParty }
        subtabPartyFellows.text = "フェロー (${partyFellows.size})"

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        box.addView(TextView(this).apply {
            text = "🤝 同行フェロー（${partyFellows.size}名）｜ 1d6行動表NPC"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
        })
        box.addView(TextView(this).apply {
            text = "フェローはHP・MP管理不要で敵の攻撃対象にならず、戦闘中に毎ラウンド1d6を振ってパーティを援護します。"
            textSize = 10.5f
            setTextColor(colorSecondary)
            setPadding(0, dp(2), 0, dp(6))
        })

        fun makeSmallBtn(label: String, textCol: Int, bgCol: Int, weight: Float = 1f, marginEndDp: Int = 4, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 10.5f
                isSingleLine = true
                setTextColor(textCol)
                backgroundTintList = ColorStateList.valueOf(bgCol)
                minWidth = 0
                minHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(0, dp(32), weight).apply { marginEnd = dp(marginEndDp) }
                setOnClickListener { onClick() }
            }
        }

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        addRow.addView(makeSmallBtn("＋ サンプルフェロー追加", Color.WHITE, colorGreen, 1.15f) {
            showRecruitStarterFellowDialog()
        })
        addRow.addView(makeSmallBtn("＋ PC/サンプルから生成", Color.WHITE, colorBlue, 1.15f, 0) {
            showGenerateFellowFromPcDialog()
        })
        box.addView(addRow)

        fun renderFellowCard(f: FellowProfile, active: Boolean): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5) }

                val posLabel = if (f.preferFrontline) "前線同行" else "後方同行"
                val rewLabel = if (f.wantsReward) "報酬:希望" else "報酬:不要"
                val fHeadRow = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 0, 0, dp(4))
                    setOnClickListener {
                        val matchedPc = savedCharacters.firstOrNull { it.characterName == f.name }
                        if (matchedPc != null) {
                            openCharacterStatusScreen(matchedPc.id)
                        } else {
                            showEditFellowDialog(f)
                        }
                    }
                }
                fHeadRow.addView(
                    PixelArtIconRenderer.createAvatarImageView(
                        context = this@MainActivity,
                        spriteId = PixelArtIconRenderer.resolveForFellow(f),
                        sizeDp = 44,
                        bgHex = "#0B1120",
                        borderHex = if (active) "#34D399" else "#64748B"
                    ).apply {
                        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
                    }
                )
                val fInfoCol = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                fInfoCol.addView(TextView(this@MainActivity).apply {
                    text = "${f.name} ［Lv.${f.level} / ${f.race} / $posLabel / $rewLabel］"
                    textSize = 12.2f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (active) colorGreen else colorSecondary)
                })
                fInfoCol.addView(TextView(this@MainActivity).apply {
                    text = "技能: ${f.skillsSummary}\n${f.compactTablePreview()}"
                    textSize = 10.4f
                    setTextColor(colorPrimary)
                    setPadding(0, dp(2), 0, 0)
                })
                fHeadRow.addView(fInfoCol)
                addView(fHeadRow)

                val btnRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                btnRow.addView(makeSmallBtn("🎲 1d6試振", colorAmber, colorSurface, 1f) {
                    val d6 = Random.nextInt(1, 7)
                    val r = f.rowFor1d6(d6)
                    val txt = r.options.mapIndexed { i, opt ->
                        "候補${i + 1}: ${opt.title}\n  ${opt.dialogue}\n  効果: ${opt.summaryText()}"
                    }.joinToString("\n\n")
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("🎲 ${f.name} の1d6行動ロール: 出目【$d6】（${r.rollRange}欄）")
                        .setMessage(txt)
                        .setPositiveButton("OK", null)
                        .show()
                })
                btnRow.addView(makeSmallBtn("✏️ 設定", colorBlue, colorSurface, 0.9f) {
                    showEditFellowDialog(f)
                })
                if (active) {
                    btnRow.addView(makeSmallBtn("待機へ", colorSecondary, colorSurface, 0.85f, 0) {
                        FellowRepository.setPartyMembership(this@MainActivity, f.id, false)
                        renderPartyFellowsSection()
                    })
                } else {
                    btnRow.addView(makeSmallBtn("＋同行", colorGreen, colorSurface, 0.85f) {
                        FellowRepository.setPartyMembership(this@MainActivity, f.id, true)
                        renderPartyFellowsSection()
                    })
                    btnRow.addView(makeSmallBtn("削除", colorRed, colorSurface, 0.7f, 0) {
                        FellowRepository.delete(this@MainActivity, f.id)
                        renderPartyFellowsSection()
                    })
                }
                addView(btnRow)
            }
        }

        if (partyFellows.isEmpty()) {
            box.addView(TextView(this).apply {
                text = "現在同行中のフェローはいません。"
                textSize = 11f
                setTextColor(colorSecondary)
            })
        } else {
            partyFellows.forEach { box.addView(renderFellowCard(it, active = true)) }
        }

        if (standbyFellows.isNotEmpty()) {
            box.addView(TextView(this).apply {
                text = if (isStandbyFellowsExpanded) "▼ 待機中のフェロー（${standbyFellows.size}名）を隠す" else "▶ 待機中のフェロー（${standbyFellows.size}名）を表示"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorSecondary)
                setPadding(dp(4), dp(8), dp(4), dp(4))
                setOnClickListener {
                    isStandbyFellowsExpanded = !isStandbyFellowsExpanded
                    renderPartyFellowsSection()
                }
            })
            if (isStandbyFellowsExpanded) {
                standbyFellows.forEach { box.addView(renderFellowCard(it, active = false)) }
            }
        }

        containerPartyFellows.addView(box)
    }

    private fun showRecruitStarterFellowDialog() {
        val starters = FellowGenerator.STARTER_FELLOWS
        val labels = starters.map { f ->
            "${f.name} (Lv.${f.level} ${f.race} / ${f.skillsSummary})\n  ${f.bioNote}"
        }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("サンプルフェローを同行枠へ追加（全${starters.size}種）")
            .setItems(labels) { _, idx ->
                val picked = starters[idx].copy(id = UUID.randomUUID().toString(), inParty = true)
                FellowRepository.upsert(this, picked)
                renderPartyFellowsSection()
                Toast.makeText(this, "「${picked.name}」を同行フェローに追加しました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showGenerateFellowFromPcDialog() {
        val candidates = mutableListOf<Pair<String, CharacterSheet>>()
        savedCharacters.forEach { pc ->
            val tag = if (pc.inParty) "[作成済/出撃]" else "[作成済/待機]"
            candidates.add("$tag ${pc.characterName} (Lv.${pc.adventurerLevel()} ${pc.race} / ${pc.learnedSkillsCompactSummary()})" to pc)
        }
        SampleCharacterCatalog.ALL_SAMPLES.forEach { tpl ->
            candidates.add("[サンプル群] ${tpl.title} (Lv.${tpl.sheet.adventurerLevel()} ${tpl.sheet.race})" to tpl.sheet)
        }
        if (candidates.isEmpty()) return

        StyledChoiceDialog.Builder(this)
            .setTitle("フェロー化するキャラクターを選択")
            .setItems(candidates.map { it.first }.toTypedArray()) { _, which ->
                val srcSheet = candidates[which].second
                val generated = FellowGenerator.fromCharacterSheet(srcSheet).copy(inParty = true)
                FellowRepository.upsert(this, generated)
                renderPartyFellowsSection()
                Toast.makeText(this, "「${generated.name}」の1d6行動表を自動生成して同行登録しました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showEditFellowDialog(f: FellowProfile) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }
        val etFName = EditText(this).apply { setText(f.name); hint = "フェロー名" }
        val cbFront = CheckBox(this).apply {
            text = "戦闘時は前線エリアに同行する（OFFで自軍後方エリア）"
            isChecked = f.preferFrontline
        }
        val cbReward = CheckBox(this).apply {
            text = "報酬・戦利品の等分分配を希望する（ルールブックⅠ p.262）"
            isChecked = f.wantsReward
        }
        root.addView(etFName)
        root.addView(cbFront)
        root.addView(cbReward)

        val rowEditors = f.rows.map { row ->
            val firstOpt = row.options.firstOrNull() ?: FellowActionOption("援護")
            val lbl = TextView(this).apply {
                text = "🎲 出目 ${row.rollRange}（想定出目 ${row.assumedRoll}）主力行動名・セリフ・達成値"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(2))
            }
            val etTitle = EditText(this).apply { setText(firstOpt.title); hint = "行動名" }
            val etLine = EditText(this).apply { setText(firstOpt.dialogue); hint = "セリフ" }
            val etAch = EditText(this).apply {
                setText(firstOpt.achieveVal.toString())
                hint = "達成値"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
            }
            root.addView(lbl); root.addView(etTitle); root.addView(etLine); root.addView(etAch)
            Triple(etTitle, etLine, etAch)
        }

        AlertDialog.Builder(this)
            .setTitle("フェロー設定・行動表編集")
            .setView(ScrollView(this).apply { addView(root) })
            .setPositiveButton("保存") { _, _ ->
                val updatedRows = f.rows.mapIndexed { idx, r ->
                    val (etT, etL, etA) = rowEditors[idx]
                    val first = (r.options.firstOrNull() ?: FellowActionOption("援護")).copy(
                        title = etT.text.toString().trim().ifBlank { "援護" },
                        dialogue = etL.text.toString().trim(),
                        achieveVal = etA.text.toString().toIntOrNull() ?: (f.level + 2 + r.assumedRoll)
                    )
                    val rest = r.options.drop(1)
                    r.copy(options = listOf(first) + rest)
                }
                val saved = f.copy(
                    name = etFName.text.toString().trim().ifBlank { f.name },
                    preferFrontline = cbFront.isChecked,
                    wantsReward = cbReward.isChecked,
                    rows = updatedRows
                )
                FellowRepository.upsert(this, saved)
                renderPartyFellowsSection()
                Toast.makeText(this, "フェロー設定を更新しました", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
