package com.example.sw25floating

import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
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
import com.example.sw25floating.character.CharacterActivity
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowGenerator
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.SampleCharacterCatalog
import com.example.sw25floating.character.Sw25Calc
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.StatModifier
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.WorldMapActivity
import java.text.NumberFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var db: Sw25Database
    private lateinit var calculator: RatingCalculator

    // 上部タブ＆ナビゲーション
    private lateinit var tvHomeHeaderSub: TextView
    private lateinit var tvFloatingQuickBadge: TextView
    private lateinit var scrollHomeBody: ScrollView
    private lateinit var tabHomeParty: TextView
    private lateinit var tabHomeSamples: TextView
    private lateinit var tabHomeTools: TextView
    private lateinit var panelHomeParty: LinearLayout
    private lateinit var panelHomeSamples: LinearLayout
    private lateinit var panelHomeTools: LinearLayout

    // Tab 0: パーティ・冒険
    private lateinit var tvMainWorldBanner: TextView
    private lateinit var btnResumeRegionalAdventure: Button
    private lateinit var tvPartySectionTitle: TextView
    private lateinit var tvPartySummaryBanner: TextView
    private lateinit var containerPartyMembers: LinearLayout
    private lateinit var containerPartyFellows: LinearLayout
    private var isStandbyFellowsExpanded: Boolean = false
    private lateinit var layoutStandbyWrapper: LinearLayout
    private lateinit var btnToggleStandby: TextView
    private lateinit var containerStandbyMembers: LinearLayout

    // Tab 1: サンプル群カタログ
    private lateinit var containerSampleSeriesChips: LinearLayout
    private lateinit var containerSampleRoleChips: LinearLayout
    private lateinit var etSampleSearch: EditText
    private lateinit var containerSampleCatalog: LinearLayout

    // Tab 2: ツール・設定（フロート権限・プリセット6枠・テスト計算・MOD管理）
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
    private var activeHomeTab: Int = 0
    private var isStandbyExpanded: Boolean = false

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = Sw25Database.getInstance(this)
        calculator = RatingCalculator(this)

        bindViews()
        setupHomeTabs()
        setupPartyAndSampleActions()
        setupToolsAndPresetsActions()

        reloadCharactersAndPresets()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        reloadCharactersAndPresets()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun bindViews() {
        tvHomeHeaderSub = findViewById(R.id.tv_home_header_sub)
        tvFloatingQuickBadge = findViewById(R.id.tv_floating_quick_badge)
        scrollHomeBody = findViewById(R.id.scroll_home_body)
        tabHomeParty = findViewById(R.id.tab_home_party)
        tabHomeSamples = findViewById(R.id.tab_home_samples)
        tabHomeTools = findViewById(R.id.tab_home_tools)
        panelHomeParty = findViewById(R.id.panel_home_party)
        panelHomeSamples = findViewById(R.id.panel_home_samples)
        panelHomeTools = findViewById(R.id.panel_home_tools)

        tvMainWorldBanner = findViewById(R.id.tv_main_world_banner)
        btnResumeRegionalAdventure = findViewById(R.id.btn_resume_regional_adventure)
        tvPartySectionTitle = findViewById(R.id.tv_party_section_title)
        tvPartySummaryBanner = findViewById(R.id.tv_party_summary_banner)
        containerPartyMembers = findViewById(R.id.container_party_members)
        containerPartyFellows = findViewById(R.id.container_party_fellows)
        layoutStandbyWrapper = findViewById(R.id.layout_standby_wrapper)
        btnToggleStandby = findViewById(R.id.btn_toggle_standby)
        containerStandbyMembers = findViewById(R.id.container_standby_members)

        containerSampleSeriesChips = findViewById(R.id.container_sample_series_chips)
        containerSampleRoleChips = findViewById(R.id.container_sample_role_chips)
        etSampleSearch = findViewById(R.id.et_sample_search)
        containerSampleCatalog = findViewById(R.id.container_sample_catalog)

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

    private fun setupHomeTabs() {
        val tabs = listOf(tabHomeParty, tabHomeSamples, tabHomeTools)
        val panels = listOf(panelHomeParty, panelHomeSamples, panelHomeTools)
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)

        fun switchHomeTab(index: Int) {
            activeHomeTab = index
            tabs.forEachIndexed { i, tv ->
                val active = i == index
                tv.setBackgroundResource(if (active) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
                tv.setTextColor(if (active) colorPrimary else colorSecondary)
                tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            }
            panels.forEachIndexed { i, panel ->
                panel.visibility = if (i == index) View.VISIBLE else View.GONE
            }
            scrollHomeBody.post { scrollHomeBody.scrollTo(0, 0) }
            if (index == 1) renderSampleCatalogSection()
        }

        tabHomeParty.setOnClickListener { switchHomeTab(0) }
        tabHomeSamples.setOnClickListener { switchHomeTab(1) }
        tabHomeTools.setOnClickListener { switchHomeTab(2) }
        tvFloatingQuickBadge.setOnClickListener { switchHomeTab(2) }
        findViewById<Button>(R.id.btn_go_sample_tab).setOnClickListener { switchHomeTab(1) }
    }

    private fun switchToHomeTab(index: Int) {
        when (index) {
            0 -> tabHomeParty.performClick()
            1 -> tabHomeSamples.performClick()
            2 -> tabHomeTools.performClick()
        }
    }

    private fun setupPartyAndSampleActions() {
        findViewById<Button>(R.id.btn_open_world_map).setOnClickListener {
            startActivity(Intent(this, WorldMapActivity::class.java))
        }
        btnResumeRegionalAdventure.setOnClickListener {
            val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
            val entry = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, curRegId)
                ?: ScenarioSaveRepository.listScenariosForRegion(db, curRegId).firstOrNull()
            if (entry != null) {
                startActivity(
                    Intent(this, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioId)
                )
            } else {
                startActivity(Intent(this, WorldMapActivity::class.java))
            }
        }
        findViewById<Button>(R.id.btn_open_combat).setOnClickListener {
            startActivity(Intent(this, CombatActivity::class.java))
        }
        findViewById<Button>(R.id.btn_open_shop).setOnClickListener {
            val partyFirst = savedCharacters.firstOrNull { it.inParty }
            val linkedId = partyFirst?.id ?: currentLinkedSheet()?.id ?: ""
            startActivity(Intent(this, ShopActivity::class.java).putExtra(ShopActivity.EXTRA_CHAR_ID, linkedId))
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
        findViewById<Button>(R.id.btn_open_characters).setOnClickListener {
            val targetId = savedCharacters.firstOrNull { it.inParty }?.id ?: currentLinkedSheet()?.id ?: ""
            startActivity(
                Intent(this, CharacterActivity::class.java)
                    .putExtra(CharacterActivity.EXTRA_CHAR_ID, targetId)
            )
        }
        btnToggleStandby.setOnClickListener {
            isStandbyExpanded = !isStandbyExpanded
            containerStandbyMembers.visibility = if (isStandbyExpanded) View.VISIBLE else View.GONE
            val standbyCount = savedCharacters.count { !it.inParty }
            btnToggleStandby.text = if (isStandbyExpanded) {
                "▼ 待機メンバー（${standbyCount}名）を隠す"
            } else {
                "▶ 待機メンバー（${standbyCount}名）を表示"
            }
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

    private fun recruitRecommendedParty(ids: List<String>, partyTitle: String) {
        val templates = ids.mapNotNull { id ->
            SampleCharacterCatalog.ALL_SAMPLES.firstOrNull { it.sampleId == id }
        }
        if (templates.isEmpty()) return
        val names = templates.joinToString("\n") { "・${it.title}（${it.sheet.race}）" }
        AlertDialog.Builder(this)
            .setTitle("⚡ $partyTitle を編成")
            .setMessage("以下のサンプルキャラクター4名を複製して現在のパーティへ追加しますか？\n\n$names")
            .setPositiveButton("一括加入してパーティ表示") { _, _ ->
                templates.forEach { t -> SampleCharacterCatalog.instantiateToParty(this, t) }
                reloadCharactersAndPresets()
                switchToHomeTab(0)
                Toast.makeText(this, "$partyTitle（4名）をパーティへ追加しました！", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // Tab 0: パーティ編成＆簡易ステータスカード描画
    // =========================================================================
    private fun renderPartyDashboardSection() {
        containerPartyMembers.removeAllViews()
        containerStandbyMembers.removeAllViews()

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

        val partyList = savedCharacters.filter { it.inParty }
        val standbyList = savedCharacters.filter { !it.inParty }
        val linkedId = PresetRepository.getLinkedCharacterId(this)

        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId }
        val cal = RaxiaWorldRepository.loadCalendar(this)
        tvMainWorldBanner.text = "📍 現在地: ${curReg?.fullTitle ?: "ハーヴェス王国"} ｜ ${cal.formatDisplay()}"

        // 現在地に進行中・発生可能な地域シナリオがある時のみオープンワールド再開ボタンを表示
        val activeLocalScenario = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, curRegId)
            ?: ScenarioSaveRepository.listScenariosForRegion(db, curRegId).firstOrNull {
                ScenarioSaveRepository.hasSavedProgress(this, it.scenarioId)
            }
        if (activeLocalScenario != null) {
            val hasProg = ScenarioSaveRepository.hasSavedProgress(this, activeLocalScenario.scenarioId)
            val prefix = if (hasProg) "▶ 現在地の冒険を再開" else "🎭 現在地の物語へ入る"
            btnResumeRegionalAdventure.text = "$prefix：『${activeLocalScenario.title}』"
            btnResumeRegionalAdventure.visibility = View.VISIBLE
        } else {
            btnResumeRegionalAdventure.visibility = View.GONE
        }

        tvPartySectionTitle.text = "🛡 現在のパーティ（${partyList.size}名）"
        tvHomeHeaderSub.text = if (partyList.isEmpty()) {
            "パーティ未編成 ｜ サンプル群（全${SampleCharacterCatalog.ALL_SAMPLES.size}種）収録"
        } else {
            val avgLv = String.format(Locale.JAPAN, "%.1f", partyList.map { it.adventurerLevel() }.average())
            "パーティ ${partyList.size}名（平均Lv.$avgLv） ｜ 待機 ${standbyList.size}名"
        }

        if (partyList.isEmpty()) {
            tvPartySummaryBanner.text = "まだパーティにメンバーがいません。新規作成するか、サンプル群（全32種）から任意のキャラクターを加入させてください。"
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_result_panel)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            emptyCard.addView(TextView(this).apply {
                text = "✨ はじめてのパーティ編成"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
            })
            emptyCard.addView(TextView(this).apply {
                text = "『アーケインレリック』の新種族・希少種を含むサンプルキャラクター32種から、好きなメンバーを選んで即座に冒険や戦闘を試せます。"
                textSize = 11.5f
                setTextColor(colorSecondary)
                setPadding(0, dp(4), 0, dp(10))
            })
            val rowBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowBtns.addView(Button(this).apply {
                text = "📚 サンプル群を見る"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(colorBlue)
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) }
                setOnClickListener { switchToHomeTab(1) }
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
                "平均Lv.$avgLv ｜ 前衛目安:${frontCount}名・後衛目安:${backCount}名 ｜ 総所持金 ${fmtNum(totalGold)} G\n" +
                    "パーティ最高先制: +$bestInit ／ 最高魔物知識: +$bestLore"

            partyList.forEachIndexed { idx, pc ->
                containerPartyMembers.addView(buildCharacterStatusCard(pc, idx + 1, isPartyMember = true, isLinked = pc.id == linkedId))
            }
        }

        // 待機メンバーセクション
        if (standbyList.isEmpty()) {
            layoutStandbyWrapper.visibility = View.GONE
        } else {
            layoutStandbyWrapper.visibility = View.VISIBLE
            btnToggleStandby.text = if (isStandbyExpanded) {
                "▼ 待機メンバー（${standbyList.size}名）を隠す"
            } else {
                "▶ 待機メンバー（${standbyList.size}名）を表示"
            }
            containerStandbyMembers.visibility = if (isStandbyExpanded) View.VISIBLE else View.GONE
            standbyList.forEachIndexed { idx, pc ->
                containerStandbyMembers.addView(buildCharacterStatusCard(pc, idx + 1, isPartyMember = false, isLinked = pc.id == linkedId))
            }
        }

        renderPartyFellowsSection()
    }

    private fun buildCharacterStatusCard(
        pc: CharacterSheet,
        orderNumber: Int,
        isPartyMember: Boolean,
        isLinked: Boolean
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
        val canLevelAnySkill = CharacterSheet.SKILL_DEFS.any { sk ->
            val cur = pc.skillLevel(sk.key)
            val diff = Sw25Calc.nextLevelDiffExp(sk.expTable, cur)
            diff != null && remExp >= diff
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        // 1段目：ロールバッジ ＋ 名前 ＋ フロート連動バッジ ＋ Lv・種族
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val roleColor = if (pc.isFrontlinePreferred()) colorRed else colorBlue
        val spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc)
        headerRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = spriteId,
                sizeDp = 34,
                bgHex = "#0B1120",
                borderHex = if (pc.isFrontlinePreferred()) "#F87171" else "#38BDF8"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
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
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        })
        headerRow.addView(TextView(this).apply {
            val prefix = if (isPartyMember) "#$orderNumber " else "[待機] "
            text = "$prefix${pc.characterName}"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (isLinked) {
            headerRow.addView(TextView(this).apply {
                text = "★フロート連動"
                textSize = 9.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorAmber)
                setPadding(dp(4), 0, dp(4), 0)
            })
        }
        card.addView(headerRow)

        // サブタイトル行：Lv・種族・所持金・残EXP
        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(5))
        }
        subRow.addView(TextView(this).apply {
            text = "Lv.${pc.adventurerLevel()} ／ ${pc.race}"
            textSize = 11.5f
            setTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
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

        // 2段目：簡易ステータスグリッド（HP / MP / 回避・防護 / 抵抗・先制）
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

        // 3段目：習得技能 ＆ 主力武器／魔力サマリー（＋OPBパーソナリティ・剣の恩寵・ヴァグランツ情報）
        val partyOnly = savedCharacters.filter { it.inParty }
        val myPartyIdx = partyOnly.indexOfFirst { it.id == pc.id }
        val leftNeighbor = if (isPartyMember && partyOnly.size >= 2 && myPartyIdx >= 0) {
            partyOnly[(myPartyIdx - 1 + partyOnly.size) % partyOnly.size].characterName
        } else ""
        val opbBadges = mutableListOf<String>()
        if (pc.isVagrant) opbBadges.add("🦅ヴァグランツ")
        if (pc.swordGraceEnabled) {
            opbBadges.add(if (pc.swordGraceAvailable) "✨剣の恩寵:可" else "剣の恩寵:済")
        }
        if (pc.personalityCreed1.isNotBlank()) {
            opbBadges.add("信条:${listOf(pc.personalityCreed1, pc.personalityCreed2).filter { it.isNotBlank() }.joinToString("・")}")
        }
        if (pc.neighborRelation.isNotBlank()) {
            val nbLbl = if (leftNeighbor.isNotBlank()) "左隣($leftNeighbor)" else "左隣"
            opbBadges.add("$nbLbl:${pc.neighborRelation}")
        }
        val opbLine = if (opbBadges.isNotEmpty()) "\n" + opbBadges.joinToString(" ｜ ") else ""
        card.addView(TextView(this).apply {
            text = "技能: ${pc.learnedSkillsCompactSummary()}\n${pc.primaryActionSummary()}$opbLine"
            textSize = 11f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(colorPrimary)
            setPadding(0, dp(6), 0, dp(6))
        })

        // 4段目：ワンタップ操作ボタン列
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun makeActionBtn(label: String, textCol: Int, bgCol: Int, weight: Float = 1f, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 10.5f
                isSingleLine = true
                setTextColor(textCol)
                backgroundTintList = ColorStateList.valueOf(bgCol)
                minWidth = 0
                minHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(0, dp(32), weight).apply { marginEnd = dp(4) }
                setOnClickListener { onClick() }
            }
        }

        actionRow.addView(
            makeActionBtn("✏️ 編集", Color.WHITE, colorBlue, 0.95f) {
                startActivity(
                    Intent(this, CharacterActivity::class.java)
                        .putExtra(CharacterActivity.EXTRA_CHAR_ID, pc.id)
                )
            }
        )
        actionRow.addView(
            makeActionBtn("🐎 従者", colorAmber, colorSurface, 0.9f) {
                startActivity(
                    Intent(this, CharacterActivity::class.java)
                        .putExtra(CharacterActivity.EXTRA_CHAR_ID, pc.id)
                        .putExtra(CharacterActivity.EXTRA_OPEN_TAB, 5)
                )
            }
        )
        actionRow.addView(
            makeActionBtn("🛒 店舗", Color.WHITE, colorGreen, 0.9f) {
                startActivity(
                    Intent(this, ShopActivity::class.java)
                        .putExtra(ShopActivity.EXTRA_CHAR_ID, pc.id)
                )
            }
        )
        actionRow.addView(
            makeActionBtn(if (isLinked) "★連動中" else "🎯 フロート連動", if (isLinked) colorAmber else colorPrimary, colorSurface, 1.25f) {
                presets = PresetRepository.switchLinkedCharacter(this, pc.id)
                activeSlot = PresetRepository.getActiveSlot(this)
                applyPresetToTestInputs(presets.getOrNull(activeSlot))
                reloadCharactersAndPresets()
                Toast.makeText(this, "フロート計算機を「${pc.characterName}」に連動しました", Toast.LENGTH_SHORT).show()
            }
        )
        if (isPartyMember) {
            actionRow.addView(
                makeActionBtn("待機へ", colorSecondary, colorSurface, 0.85f) {
                    CharacterRepository.setPartyMembership(this, pc.id, false)
                    reloadCharactersAndPresets()
                    Toast.makeText(this, "「${pc.characterName}」を待機メンバーへ移しました", Toast.LENGTH_SHORT).show()
                }.apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
                }
            )
        } else {
            actionRow.addView(
                makeActionBtn("＋参加", colorGreen, colorSurface, 0.85f) {
                    CharacterRepository.setPartyMembership(this, pc.id, true)
                    reloadCharactersAndPresets()
                    Toast.makeText(this, "「${pc.characterName}」をパーティへ復帰させました", Toast.LENGTH_SHORT).show()
                }
            )
            actionRow.addView(
                makeActionBtn("削除", colorRed, colorSurface, 0.7f) {
                    confirmDeleteCharacter(pc)
                }.apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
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
    // Tab 1: サンプルキャラクター群カタログ描画 ＆ 詳細確認 ＆ パーティ加入
    // =========================================================================
    private fun renderSampleCatalogSection() {
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorSurface = ContextCompat.getColor(this, R.color.surface_input)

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
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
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
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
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
                setBackgroundResource(R.drawable.bg_result_panel)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }

            // ヘッダー：タイトル ＋ シリーズ区分 ＋ 加入済みバッジ
            val hRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            hRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = this,
                    spriteId = PixelArtIconRenderer.resolveForCharacterSheet(s),
                    sizeDp = 32,
                    bgHex = "#0B1120",
                    borderHex = "#60A5FA"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
                }
            )
            hRow.addView(TextView(this).apply {
                text = tpl.title
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorPrimary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val seriesColor = when (tpl.seriesFilter) {
                SampleCharacterCatalog.SeriesFilter.AR_RARE -> colorAmber
                SampleCharacterCatalog.SeriesFilter.AR_NEW_OPB -> colorBlue
                else -> colorGreen
            }
            val joinedTag = if (joinedCount > 0) " [パーティ参加中×$joinedCount]" else ""
            hRow.addView(TextView(this).apply {
                text = "[${tpl.seriesFilter.label}]$joinedTag"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (joinedCount > 0) colorGreen else seriesColor)
            })
            card.addView(hRow)

            // キャッチコピー
            card.addView(TextView(this).apply {
                text = tpl.catchphrase
                textSize = 11f
                setTextColor(colorAmber)
                setPadding(0, dp(2), 0, dp(4))
            })

            // 簡易ステータス行
            card.addView(TextView(this).apply {
                text = "Lv.${s.adventurerLevel()} ${s.race} ｜ HP ${s.maxHp()} / MP $mpVal / 回避 $eva / 防護 $def / 生抵${s.vitResist()}・精抵${s.mndResist()}\n" +
                    "技能: ${s.learnedSkillsCompactSummary()} ｜ ${s.primaryActionSummary()}"
                textSize = 11f
                setLineSpacing(dp(2).toFloat(), 1f)
                setTextColor(colorSecondary)
                setPadding(0, 0, 0, dp(7))
            })

            // ボタン行（詳細確認 ／ パーティに加える）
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
                text = "＋ パーティに加える"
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
            append("種族: ${s.race} （生まれ:${s.birth} / 穢れ:${s.sin}）\n")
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
            if (arts != "なし") append("【練技・呪歌・賦術・騎芸・鼓咆】 $arts\n")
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
            text = "キャラクター名を自由に変更してパーティへ追加できます（空欄またはそのままなら標準名で加入します）。"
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
            .setTitle("「${tpl.title}」をパーティに追加")
            .setView(box)
            .setPositiveButton("パーティに加入") { _, _ ->
                val typed = etCustomName.text.toString().trim().takeIf { it.isNotEmpty() && it != tpl.title }
                val created = SampleCharacterCatalog.instantiateToParty(this, tpl, typed)
                reloadCharactersAndPresets()
                Toast.makeText(
                    this,
                    "「${created.characterName}」をパーティに加えました！（現在パーティ ${savedCharacters.count { it.inParty }}名）",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNeutralButton("加入してパーティ画面へ") { _, _ ->
                val typed = etCustomName.text.toString().trim().takeIf { it.isNotEmpty() && it != tpl.title }
                val created = SampleCharacterCatalog.instantiateToParty(this, tpl, typed)
                reloadCharactersAndPresets()
                switchToHomeTab(0)
                Toast.makeText(this, "「${created.characterName}」がパーティに参加しました！", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // Tab 2: ツール・設定（フロート権限・6枠プリセット・テスト計算・MOD管理）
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
                    renderPartyDashboardSection()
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
                Toast.makeText(this, "先にキャラクターを作成またはサンプル群から加入させてください", Toast.LENGTH_SHORT).show()
                switchToHomeTab(1)
                return@setOnClickListener
            }
            presets = PresetRepository.syncAllSlotsFromCharacter(this, sheet, notify = true)
            activeSlot = PresetRepository.getActiveSlot(this)
            applyPresetToTestInputs(presets.getOrNull(activeSlot))
            refreshPresetUi()
            Toast.makeText(
                this,
                "「${sheet.characterName}」の装備・魔法をプリセットに一括同期しました",
                Toast.LENGTH_SHORT
            ).show()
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
        renderPartyDashboardSection()
        if (activeHomeTab == 1) {
            renderSampleCatalogSection()
        }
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
            } else {
                ""
            }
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
                .setMessage("パーティにキャラクターを作成またはサンプル群から追加すると、装備武器や攻撃魔法がプリセットと自動連動します。テスト計算欄の数値を手動登録することもできます。")
                .setPositiveButton("サンプル群を見る") { _, _ -> switchToHomeTab(1) }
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
                    startActivity(
                        Intent(this, CharacterActivity::class.java)
                            .putExtra(CharacterActivity.EXTRA_CHAR_ID, sheet.id)
                    )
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
                Toast.makeText(
                    this,
                    "枠${activeSlot + 1}に「${picked.title}」を連動登録しました",
                    Toast.LENGTH_SHORT
                ).show()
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
            tvFloatingQuickBadge.text = "🧮 フロート可"
            tvFloatingQuickBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
        } else {
            tvPermissionStatus.text = "他のアプリの上に表示：未許可"
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
            btnOverlayPermission.text = "オーバーレイ権限を許可する"
            tvFloatingQuickBadge.text = "🧮 ツール"
            tvFloatingQuickBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_blue))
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
            } else {
                ""
            }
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
                val rewLabel = if (f.wantsReward) "報酬分配:希望" else "報酬分配:不要"
                val fHeadRow = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 0, 0, dp(4))
                }
                fHeadRow.addView(
                    com.example.sw25floating.ui.PixelArtIconRenderer.createAvatarImageView(
                        context = this@MainActivity,
                        spriteId = com.example.sw25floating.ui.PixelArtIconRenderer.resolveForFellow(f),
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
                    val d6 = kotlin.random.Random.nextInt(1, 7)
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
                text = "現在同行中のフェローはいません（上のボタンから即戦力サンプルフェローや作成済みPCのフェローを追加できます）。"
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
                val picked = starters[idx].copy(id = java.util.UUID.randomUUID().toString(), inParty = true)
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
            val tag = if (pc.inParty) "[作成済/パーティ]" else "[作成済/待機]"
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
        val cbFront = android.widget.CheckBox(this).apply {
            text = "戦闘時は前線エリアに同行する（OFFで自軍後方エリア）"
            isChecked = f.preferFrontline
        }
        val cbReward = android.widget.CheckBox(this).apply {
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
            .setView(android.widget.ScrollView(this).apply { addView(root) })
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
