package com.example.sw25floating.combat

import com.example.sw25floating.ui.StyledChoiceDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import org.json.JSONArray
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.RatingCalculator
import android.widget.FrameLayout
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.MonstrousLoreCatalog
import com.example.sw25floating.character.EpicTreasuryCatalog
import kotlin.math.min
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowGenerator
import com.example.sw25floating.character.SampleCharacterCatalog
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterMagic
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.MasterMonsterPart
import com.example.sw25floating.data.MasterMonsterSpoil
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.WorldCombatPayload
import kotlin.math.abs
import org.json.JSONObject

class CombatActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_WORLD_ENCOUNTER_JSON = "extra_world_encounter_json"
        const val EXTRA_SCENARIO_BATTLE_JSON = "extra_scenario_battle_json"
        const val EXTRA_SCENARIO_RESULT_JSON = "extra_scenario_result_json"
    }

    private var activeWorldPayload: WorldCombatPayload? = null
    private var activeScenarioJson: JSONObject? = null
    private var worldVictoryRecorded: Boolean = false

    private lateinit var engine: BasicCombatEngine
    private lateinit var db: Sw25Database

    private lateinit var tvBattlefield: TextView
    private lateinit var tvCombatLog: TextView
    private lateinit var svCombatLog: ScrollView
    private lateinit var tvTurnPrompt: TextView

    private lateinit var tvCombatModeTitle: TextView
    private lateinit var btnToggleCombatRule: Button
    private lateinit var btnSrpgTerrain: Button
    private lateinit var btnExpertDistance: Button
    private lateinit var btnSrpgFit: Button
    private lateinit var svBasicField: ScrollView
    private lateinit var containerBasicVisualZones: LinearLayout
    private lateinit var frameSrpgBoard: FrameLayout
    private lateinit var srpgBoardView: ExpertSrpgBoardView
    private lateinit var hsvSrpgQuickBar: HorizontalScrollView
    private lateinit var panelSrpgQuickBar: LinearLayout
    private lateinit var tvSrpgTapHint: TextView
    private lateinit var hsvUnitStatusStrip: HorizontalScrollView
    private lateinit var containerUnitStatusCards: LinearLayout
    private lateinit var containerResolutionCard: LinearLayout

    private var isRawLogExpanded: Boolean = false
    private var selectedActionCardIndex: Int = -1
    private var lastParsedLogSize: Int = -1
    private var pendingMovePreviewHex: HexCoord? = null

    private lateinit var panelSetup: LinearLayout
    private lateinit var panelPrep: LinearLayout
    private lateinit var panelDeploy: LinearLayout
    private lateinit var panelSecondPrep: LinearLayout
    private lateinit var panelAllyCommand: LinearLayout
    private lateinit var panelEnemyCommand: LinearLayout
    private lateinit var panelFinished: LinearLayout
    private lateinit var btnToggleFixed: Button
    private lateinit var btnExpertAmbush: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_combat)

        db = Sw25Database.getInstance(this)
        engine = BasicCombatEngine(RatingCalculator(this), db = db).apply {
            onPcFumbleExp = { sheetId, unitName, rollContext ->
                val updated = CharacterRepository.recordCombatFumbleExp(this@CombatActivity, sheetId, rollContext)
                if (updated != null) {
                    log("  🎯 [経験点自動反映] $unitName のシートへピンゾロ +50 EXP を自動保存！(総EXP:${updated.exp} / 残EXP:${updated.remainingExp()})")
                }
            }
            onSwordGraceConsumed = { sheetId, _ ->
                CharacterRepository.setSwordGraceAvailability(this@CombatActivity, sheetId, false)
            }
            onGoldEnchantPtsChanged = { sheetId, weaponName, kind, newPts, maxPts, kugane ->
                if (sheetId.isNotBlank()) {
                    val pc = CharacterRepository.loadAll(this@CombatActivity).firstOrNull { it.id == sheetId }
                    if (pc != null) {
                        val wList = pc.weapons.toMutableList()
                        val idx = wList.indexOfFirst { it.name == weaponName && it.note.contains("黄金呪刻:") }
                        if (idx >= 0) {
                            val oldW = wList[idx]
                            val newNote = com.example.sw25floating.scenario.GriffonRoadCampaignEngine.formatWeaponNoteWithGoldEnchant(
                                oldW.note, "【${kind}の呪刻】", newPts, maxPts, kugane
                            )
                            wList[idx] = oldW.copy(note = newNote)
                            CharacterRepository.upsert(this@CombatActivity, pc.copy(weapons = wList))
                        }
                    }
                }
            }
            onFieldEnchantGoldSpent = { costG, reason ->
                com.example.sw25floating.scenario.ScenarioPartyHelper.payPartyGold(this@CombatActivity, costG, reason)
            }
        }

        activeWorldPayload = intent.getStringExtra(EXTRA_WORLD_ENCOUNTER_JSON)
            ?.let { WorldCombatPayload.fromJsonString(it) }
        activeScenarioJson = intent.getStringExtra(EXTRA_SCENARIO_BATTLE_JSON)
            ?.takeIf { it.isNotBlank() }
            ?.let { try { JSONObject(it) } catch (_: Exception) { null } }

        bindViews()
        initAutoRaxiaBattlefieldTheme()
        setupListeners()
        initDefaultRoster()
        refreshUi()
    }

    private fun bindViews() {
        tvCombatModeTitle = findViewById(R.id.tv_combat_mode_title)
        btnToggleCombatRule = findViewById(R.id.btn_toggle_combat_rule)
        btnSrpgTerrain = findViewById(R.id.btn_srpg_terrain)
        btnExpertDistance = findViewById(R.id.btn_expert_distance)
        btnSrpgFit = findViewById(R.id.btn_srpg_fit)
        svBasicField = findViewById(R.id.sv_basic_field)
        containerBasicVisualZones = findViewById(R.id.container_basic_visual_zones)
        frameSrpgBoard = findViewById(R.id.frame_srpg_board)
        srpgBoardView = findViewById(R.id.srpg_board_view)
        hsvSrpgQuickBar = findViewById(R.id.hsv_srpg_quick_bar)
        panelSrpgQuickBar = findViewById(R.id.panel_srpg_quick_bar)
        tvSrpgTapHint = findViewById(R.id.tv_srpg_tap_hint)
        hsvUnitStatusStrip = findViewById(R.id.hsv_unit_status_strip)
        containerUnitStatusCards = findViewById(R.id.container_unit_status_cards)
        containerResolutionCard = findViewById(R.id.container_resolution_card)
        srpgBoardView.engine = engine

        tvBattlefield = findViewById(R.id.tv_combat_field)
        tvCombatLog = findViewById(R.id.tv_combat_log)
        svCombatLog = findViewById(R.id.sv_combat_log)
        tvTurnPrompt = findViewById(R.id.tv_turn_prompt)

        panelSetup = findViewById(R.id.panel_setup)
        panelPrep = findViewById(R.id.panel_prep)
        panelDeploy = findViewById(R.id.panel_deploy)
        panelSecondPrep = findViewById(R.id.panel_second_prep)
        panelAllyCommand = findViewById(R.id.panel_ally_command)
        panelEnemyCommand = findViewById(R.id.panel_enemy_command)
        panelFinished = findViewById(R.id.panel_finished)
        btnToggleFixed = findViewById(R.id.btn_toggle_monster_fixed)
        btnExpertAmbush = findViewById(R.id.btn_expert_ambush)
    }

    private fun initDefaultRoster() {
        val partyPcs = CharacterRepository.loadPartyMembers(this)
        val allSavedPcs = CharacterRepository.loadAll(this)
        when {
            partyPcs.isNotEmpty() -> {
                partyPcs.forEach { engine.addAllyFromSheet(it) }
                engine.log("パーティ編成から ${partyPcs.size} 名を戦場へ配置しました。")
            }
            allSavedPcs.isNotEmpty() -> {
                allSavedPcs.take(4).forEach { engine.addAllyFromSheet(it) }
                engine.log("待機中キャラクターから ${allSavedPcs.take(4).size} 名を仮配置しました。")
            }
            else -> {
                engine.addSamplePartyIfEmpty()
                engine.log("登録済みパーティがないため体験用サンプル3名を仮配置しました（初期画面の「サンプル群」タブから32種の公式サンプルをパーティに加えられます）。")
            }
        }
        val partyFellows = FellowRepository.loadPartyFellows(this)
        if (partyFellows.isNotEmpty()) {
            partyFellows.forEach { engine.addFellowUnit(it) }
            engine.log("同行フェロー ${partyFellows.size} 名（${partyFellows.joinToString("・") { it.name }}）が参加しました。")
        }
        val payload = activeWorldPayload
        if (payload != null) {
            engine.log("🗺 ${payload.title}")
            var firstEnemy = true
            for ((mId, cnt) in payload.monsterIds) {
                val found = db.searchMonsters(includeDetails = true).firstOrNull { it.id == mId }
                    ?: db.searchMonsters(query = mId.substringAfterLast("_"), includeDetails = true).firstOrNull()
                    ?: fallbackMonsters().first()
                val shards = if (firstEnemy) payload.swordShardsOnLeader else 0
                firstEnemy = false
                engine.addEnemyFromMonster(found, cnt, shards)
                engine.log("  出現敵: Lv.${found.level} ${found.name} ×${cnt}体" + (if (shards > 0) "（剣のかけら${shards}個）" else ""))
            }
        }
        applyScenarioBattleModifiersIfNeeded()
        engine.log("編成フェイズ：味方PC・騎獣・ゴーレム・フェローと敵魔物を確認して「戦闘開始」を押してください。")
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btn_combat_back).setOnClickListener {
            deliverScenarioBattleResultIfNeeded()
            finish()
        }
        findViewById<Button>(R.id.btn_combat_inspect).setOnClickListener { showBattleInspectDialog() }

        btnToggleFixed.setOnClickListener {
            engine.useMonsterFixedValue = !engine.useMonsterFixedValue
            refreshUi()
        }

        btnToggleCombatRule.setOnClickListener {
            engine.isExpertCombatMode = !engine.isExpertCombatMode
            pendingMovePreviewHex = null
            if (engine.isExpertCombatMode) {
                if (engine.units.all { it.expertX == 0.0 && it.expertY == 0.0 }) {
                    ExpertCombatRules.deployInitial2dFormation(
                        engine.units,
                        engine.expertEncounterDistanceM,
                        engine.terrainMap,
                        engine.deployFormationStyle
                    )
                }
                srpgBoardView.overlayPreview = null
                srpgBoardView.fitAllUnits()
                engine.log("🗺 【熟練戦闘ヘクスマップ(${engine.battlefieldTheme.title})】へ切り替えました（遭遇距離:${engine.expertEncounterDistanceM}m）。")
            } else {
                srpgBoardView.overlayPreview = null
                engine.log("📋 【基本戦闘モード(3エリア制)】へ切り替えました。")
            }
            refreshUi()
        }

        btnSrpgTerrain.setOnClickListener {
            showBattlefieldTerrainThemeDialog()
        }

        btnExpertDistance.setOnClickListener {
            showExpertEncounterDistanceDialog()
        }

        btnSrpgFit.setOnClickListener {
            srpgBoardView.overlayPreview = null
            srpgBoardView.fitAllUnits()
        }

        srpgBoardView.onGridCoordinateTapped = { gx, gy ->
            handleSrpgGridCoordinateTapped(gx, gy)
        }
        srpgBoardView.onUnitTapped = { tappedUnit ->
            handleSrpgUnitTokenTapped(tappedUnit)
        }

        findViewById<Button>(R.id.btn_et_treasure_setup).setOnClickListener {
            showEtTreasureSetupDialog()
        }

        btnExpertAmbush.setOnClickListener {
            showExpertPcAmbushDialog()
        }

        findViewById<Button>(R.id.btn_second_prep_cover).setOnClickListener { showPrepCoverDialog() }
        findViewById<Button>(R.id.btn_second_prep_buff).setOnClickListener { showPrepBuffDialog() }
        findViewById<Button>(R.id.btn_confirm_second_prep).setOnClickListener {
            engine.confirmSecondPrepAndBeginRound1()
            srpgBoardView.fitAllUnits()
            refreshUi()
        }

        findViewById<Button>(R.id.btn_roll_et_treasure_drop).setOnClickListener {
            showEtTreasureDropDialog()
        }

        findViewById<Button>(R.id.btn_add_ally).setOnClickListener { showAddAllyDialog() }
        findViewById<Button>(R.id.btn_add_enemy).setOnClickListener { showAddEnemyDialog() }
        findViewById<Button>(R.id.btn_clear_roster).setOnClickListener {
            battleRewardAwarded = false
            engine.units.clear()
            engine.logs.clear()
            engine.phase = CombatPhase.SETUP
            initDefaultRoster()
            refreshUi()
        }
        findViewById<Button>(R.id.btn_start_battle).setOnClickListener {
            if (engine.allies().isEmpty() || engine.enemies().isEmpty()) {
                Toast.makeText(this, "味方と敵をそれぞれ1体以上追加してください", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            engine.startCombatPreparation()
            refreshUi()
        }

        findViewById<Button>(R.id.btn_prep_cover).setOnClickListener { showPrepCoverDialog() }
        findViewById<Button>(R.id.btn_prep_buff).setOnClickListener { showPrepBuffDialog() }
        findViewById<Button>(R.id.btn_run_checks).setOnClickListener {
            engine.runKnowledgeAndInitiative()
            refreshUi()
        }

        findViewById<Button>(R.id.btn_toggle_deploy).setOnClickListener { showDeployToggleDialog() }
        findViewById<Button>(R.id.btn_confirm_deploy).setOnClickListener {
            val err = engine.confirmAllyDeployment()
            if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
            refreshUi()
        }

        findViewById<Button>(R.id.btn_cmd_switch_actor).setOnClickListener { showSwitchAllyDialog() }
        findViewById<Button>(R.id.btn_cmd_move).setOnClickListener { showMoveDialog() }
        findViewById<Button>(R.id.btn_cmd_attack).setOnClickListener { showAttackDialog() }
        findViewById<Button>(R.id.btn_cmd_magic).setOnClickListener { showMagicDialog() }
        findViewById<Button>(R.id.btn_cmd_sub).setOnClickListener {
            engine.activeUnit()?.let { showSubActionMenuFor(it, isPrep = false) }
        }
        findViewById<Button>(R.id.btn_cmd_withdraw).setOnClickListener {
            val u = engine.activeUnit() ?: return@setOnClickListener
            val res = engine.prepareWithdraw(u)
            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
            else if (u.hasActed) engine.finishCurrentUnitTurn()
            refreshUi()
        }
        findViewById<Button>(R.id.btn_cmd_wait).setOnClickListener {
            val u = engine.activeUnit() ?: return@setOnClickListener
            engine.log("  ${u.name}: 待機（手番終了）")
            engine.finishCurrentUnitTurn()
            refreshUi()
        }
        findViewById<Button>(R.id.btn_cmd_retreat).setOnClickListener {
            StyledChoiceDialog.Builder(this)
                .setTitle("戦闘を終了しますか？")
                .setItems(arrayOf("撤退・逃走で終了", "敵降伏・勝利扱いで終了")) { _, which ->
                    engine.endCombatManually(if (which == 0) "撤退" else "終了")
                    refreshUi()
                }.show()
        }

        findViewById<Button>(R.id.btn_run_enemy_turn).setOnClickListener {
            engine.runEnemyTurnAuto()
            refreshUi()
        }

        findViewById<Button>(R.id.btn_award_battle_reward).setOnClickListener {
            showBattleRewardSettlementDialog()
        }

        findViewById<Button>(R.id.btn_new_battle).apply {
            if (activeScenarioJson != null) {
                text = "🎭 シナリオ画面へ戻る"
            }
            setOnClickListener {
                if (activeScenarioJson != null) {
                    deliverScenarioBattleResultIfNeeded()
                    finish()
                    return@setOnClickListener
                }
                battleRewardAwarded = false
                engine.units.clear()
                engine.logs.clear()
                engine.phase = CombatPhase.SETUP
                initDefaultRoster()
                refreshUi()
            }
        }
    }

    // =========================================================================
    // 編成ダイアログ（味方PC・敵魔物DB追加）
    // =========================================================================
    private fun showAddAllyDialog() {
        val saved = CharacterRepository.loadAll(this)
        if (saved.isEmpty()) {
            showAddFromSampleCatalogDialog()
            return
        }
        val sortedSaved = saved.sortedByDescending { it.inParty }
        val names = sortedSaved.map { s ->
            val partyTag = if (s.inParty) "[パーティ]" else "[待機]"
            val skSummary = CharacterSheetSkillsPreview(s)
            "$partyTag ${s.characterName} (Lv.${s.adventurerLevel()} ${s.race}) $skSummary"
        }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("味方PCを戦闘に追加")
            .setItems(names) { _, which ->
                val added = engine.addAllyFromSheet(sortedSaved[which])
                engine.log("味方追加: ${added.name}（${added.race} / 特技:${added.learnedFeats.size}）")
                refreshUi()
            }
            .setNeutralButton("📚 サンプル/フェロー追加") { _, _ ->
                StyledChoiceDialog.Builder(this)
                    .setTitle("追加する種別を選択")
                    .setItems(arrayOf("📚 サンプルキャラクター群（全32種）から追加", "🤝 フェロー（登録済み／スターター6種）から追加")) { _, kindIdx ->
                        if (kindIdx == 0) showAddFromSampleCatalogDialog() else showAddFellowToBattleDialog()
                    }
                    .show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showAddFromSampleCatalogDialog() {
        val samples = SampleCharacterCatalog.ALL_SAMPLES
        val labels = samples.map { tpl ->
            "${tpl.title} (Lv.${tpl.sheet.adventurerLevel()} / ${tpl.sheet.race}) [${tpl.sheet.learnedSkillsCompactSummary()}]"
        }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("サンプルキャラクター群から味方追加（全${samples.size}種）")
            .setItems(labels) { _, idx ->
                val tpl = samples[idx]
                val tempSheet = tpl.sheet.copy()
                val added = engine.addAllyFromSheet(tempSheet)
                engine.log("サンプル味方追加: ${added.name}（${added.race}）")
                refreshUi()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun CharacterSheetSkillsPreview(s: com.example.sw25floating.character.CharacterSheet): String {
        val top = com.example.sw25floating.character.CharacterSheet.SKILL_DEFS
            .mapNotNull { def -> s.skillLevel(def.key).takeIf { it > 0 }?.let { "${def.name}$it" } }
            .take(3)
        return if (top.isEmpty()) "" else "[${top.joinToString("/")}]"
    }

    private fun showAddEnemyDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etSearch = EditText(this).apply { hint = "魔物名・分類で検索（空欄でLv1〜6一覧）" }
        val etCount = EditText(this).apply { hint = "出現数（例: 2）"; setText("1"); inputType = InputType.TYPE_CLASS_NUMBER }
        val etShards = EditText(this).apply { hint = "剣のかけら個数（例: 0）"; setText("0"); inputType = InputType.TYPE_CLASS_NUMBER }
        box.addView(etSearch); box.addView(etCount); box.addView(etShards)

        AlertDialog.Builder(this)
            .setTitle("敵魔物を検索・追加")
            .setView(box)
            .setPositiveButton("検索") { _, _ ->
                val q = etSearch.text.toString().trim()
                val cnt = etCount.text.toString().toIntOrNull()?.coerceIn(1, 10) ?: 1
                val shards = etShards.text.toString().toIntOrNull()?.coerceIn(0, 30) ?: 0
                val monsters = try {
                    if (q.isBlank()) db.searchMonsters(minLv = 1, maxLv = 6, includeDetails = true)
                    else db.searchMonsters(query = q, includeDetails = true)
                } catch (_: Exception) {
                    fallbackMonsters()
                }
                if (monsters.isEmpty()) {
                    Toast.makeText(this, "該当する魔物が見つかりません", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val shown = monsters.take(50)
                val labels = shown.map {
                    "Lv.${it.level} ${it.name} [${it.category}/知能:${it.intelligence}] (${it.parts.size}部位/能力${it.abilities.size})"
                }.toTypedArray()
                StyledChoiceDialog.Builder(this)
                    .setTitle("追加する魔物を選択（${cnt}体 / かけら${shards}個）")
                    .setItems(labels) { _, which ->
                        val chosen = shown[which]
                        if (chosen.category == "動物") {
                            val maxStacks = ((chosen.level + 4) / 5).coerceAtLeast(1)
                            val skyOpts = (0..maxStacks).map { st ->
                                if (st == 0) "通常個体として追加"
                                else "🪽 【適空種 ×$st 段階】（サイレックオード規則：命中+${st}・打撃+${st}・最大HP-${st * 5}）"
                            }.toTypedArray()
                            StyledChoiceDialog.show(
                                ctx = this,
                                icon = "🪽",
                                title = "${chosen.name} の適空種テンプレート適用",
                                subtitle = "『星座の町サイレックオード』ルール：分類「動物」の魔物に ceil(Lv/5) 回まで累積適用できます。",
                                items = skyOpts
                            ) { skySt ->
                                engine.addEnemyFromMonster(chosen, cnt, shards, skyAdaptedStacks = skySt)
                                engine.log("敵追加: ${chosen.name} ×${cnt}体" + (if (skySt > 0) "［適空種×$skySt］" else "") + if (shards > 0) "（剣のかけら${shards}個）" else "")
                                refreshUi()
                            }
                        } else {
                            engine.addEnemyFromMonster(chosen, cnt, shards)
                            engine.log("敵追加: ${chosen.name}[知能:${chosen.intelligence}] ×${cnt}体" + if (shards > 0) "（剣のかけら${shards}個）" else "")
                            refreshUi()
                        }
                    }.show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 戦闘準備（《かばう》習得者限定・△練技／△魔法／△賦術）
    // =========================================================================
    private fun showPrepCoverDialog() {
        val coverers = engine.allies().filter { it.hasCoverFeat }
        if (coverers.isEmpty()) {
            Toast.makeText(this, "《かばう》を習得している味方PCがいません", Toast.LENGTH_LONG).show()
            return
        }
        StyledChoiceDialog.Builder(this)
            .setTitle("《かばう》を実行する味方（習得者のみ）")
            .setItems(coverers.map { it.name }.toTypedArray()) { _, aIdx ->
                val actor = coverers[aIdx]
                val others = engine.allies().filter { it.id != actor.id }
                if (others.isEmpty()) return@setItems
                StyledChoiceDialog.Builder(this)
                    .setTitle("${actor.name} がかばう対象")
                    .setItems(others.map { it.name }.toTypedArray()) { _, tIdx ->
                        engine.declareCover(actor, others[tIdx])
                        refreshUi()
                    }.show()
            }.show()
    }

    private fun showPrepBuffDialog() {
        val allies = engine.allies()
        StyledChoiceDialog.Builder(this)
            .setTitle("△戦闘準備を行う味方を選択")
            .setItems(allies.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, idx ->
                showSubActionMenuFor(allies[idx], isPrep = true)
            }.show()
    }

    private fun showDeployToggleDialog() {
        val allies = engine.allies().filter { it.companionType != "fellow" }
        if (engine.isExpertCombatMode) {
            val labels = allies.map {
                "${it.name} : 現在座標 (${ExpertCombatRules.fmtCoord(it.expertX)}, ${ExpertCombatRules.fmtCoord(it.expertY)})"
            }.toTypedArray()
            StyledChoiceDialog.Builder(this)
                .setTitle("📍 初期2D座標を調整する味方を選択（盤面タップでも変更可）")
                .setItems(labels) { _, idx ->
                    val u = allies[idx]
                    srpgBoardView.selectedUnitId = u.id
                    val presets = listOf(
                        "前衛中央ヘクス Hex(0, 0)" to (0.0 to 0.0),
                        "前衛左翼ヘクス Hex(-2, 0)" to (-2.0 to 0.0),
                        "前衛右翼ヘクス Hex(+2, 0)" to (2.0 to 0.0),
                        "中衛支援ヘクス Hex(+1, -2)［後方2m］" to (1.0 to -2.0),
                        "後衛左ヘクス Hex(0, -4)［後方4m］" to (0.0 to -4.0),
                        "後衛右ヘクス Hex(+3, -4)［後方4m］" to (3.0 to -4.0)
                    )
                    StyledChoiceDialog.show(
                        context = this,
                        title = "${u.name} の初期座標を選択（敵から${engine.expertEncounterDistanceM}m以上）",
                        options = presets.map { it.first }
                    ) { pIdx ->
                        val (nx, ny) = presets[pIdx].second
                        val err = engine.setAllyInitial2dPosition(u, nx, ny)
                        if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                        srpgBoardView.fitAllUnits()
                        refreshUi()
                    }
                }.show()
            return
        }
        val labels = allies.map { "${it.name} : 現在【${it.area.label}】" }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("タップして前線／後方を切替")
            .setItems(labels) { _, idx ->
                val u = allies[idx]
                val nextArea = if (u.area == BasicArea.FRONTLINE) BasicArea.ALLY_BACK else BasicArea.FRONTLINE
                u.area = nextArea
                if (u.isMounted) {
                    engine.units.filter { it.companionType == "mount" && it.ownerUnitId == u.id }.forEach { it.area = nextArea }
                } else if (u.companionType == "mount") {
                    engine.units.find { it.id == u.ownerUnitId && it.isMounted }?.let { it.area = nextArea }
                }
                refreshUi()
            }.show()
    }

    private fun showSwitchAllyDialog() {
        val avail = engine.activeAlliesWithFellows().filter { !it.hasActed }
        if (avail.isEmpty()) return
        StyledChoiceDialog.Builder(this)
            .setTitle("行動する味方を選択（同陣営内は任意順）")
            .setItems(avail.map { "${it.name} [${engine.unitLocationLabel(it)}] ${it.hpSummary()}" }.toTypedArray()) { _, idx ->
                engine.selectActiveUnit(avail[idx])
                refreshUi()
            }.show()
    }

    // =========================================================================
    // 移動コマンド
    // =========================================================================
    private fun showMoveDialog() {
        val u = engine.activeUnit() ?: return
        if (engine.isExpertCombatMode) {
            showExpert2dMoveDialog(u)
            return
        }
        val options = mutableListOf<Pair<String, () -> String>>()
        options.add("制限移動（${u.area.label}に留まる：魔法・射撃・呪歌が可能）" to { engine.moveUnit(u, MoveType.LIMITED, u.area) })
        if (u.area == BasicArea.ALLY_BACK) {
            options.add("通常移動 → 前線エリア（魔法・射撃・呪歌不可）" to { engine.moveUnit(u, MoveType.NORMAL, BasicArea.FRONTLINE) })
            options.add("全力移動 → 敵軍後方エリア（回避-4・主動作不可）" to { engine.moveUnit(u, MoveType.FULL, BasicArea.ENEMY_BACK) })
        } else if (u.area == BasicArea.FRONTLINE) {
            options.add("通常移動 → 敵軍後方エリア（前線突破時のみ）" to { engine.moveUnit(u, MoveType.NORMAL, BasicArea.ENEMY_BACK) })
            options.add("通常移動 → 自軍後方エリア（後退・乱戦離脱）" to { engine.moveUnit(u, MoveType.NORMAL, BasicArea.ALLY_BACK) })
        } else if (u.area == BasicArea.ENEMY_BACK) {
            options.add("通常移動 → 前線エリア（後退）" to { engine.moveUnit(u, MoveType.NORMAL, BasicArea.FRONTLINE) })
            options.add("全力移動 → 自軍後方エリア（回避-4・主動作不可）" to { engine.moveUnit(u, MoveType.FULL, BasicArea.ALLY_BACK) })
        }
        StyledChoiceDialog.Builder(this)
            .setTitle("${u.name} の移動を選択")
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                val res = options[which].second.invoke()
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                else if (u.hasActed) engine.finishCurrentUnitTurn()
                refreshUi()
            }.show()
    }

    // =========================================================================
    // 攻撃コマンド（複数装備武器切替・習得済み宣言特技・《マルチアクション》・攻撃障害表示）
    // =========================================================================
    private fun showAttackDialog(afterMultiActionMagic: Boolean = false) {
        val u = engine.activeUnit() ?: return
        if (u.companionType == "fellow") {
            showFellow1d6TurnDialog(u)
            return
        }
        val enemies = engine.activeEnemies()
        if (enemies.isEmpty()) return

        // 複数武器または【ファイアブレス】待機中なら攻撃手段を選択可能にする
        val hasFireBreath = u.effects.any { it.sourceKey == "art:ファイアブレス" }
        if ((u.weaponOptions.size >= 2 || hasFireBreath) && !afterMultiActionMagic) {
            val weaponLabels = u.weaponOptions.mapIndexed { idx, w ->
                val sel = if (idx == u.selectedWeaponIndex) "★" else "・"
                val bulletNote = if (w.attackKind == "gun" && u.loadedBullet != null) " [装填:${u.loadedBullet!!.magicName}]" else ""
                if (u.use2dFlatDamage) "$sel ${w.name} 命+${w.hitBase} 打撃2d+${w.db}" else "$sel ${w.name}(${w.usage}) 命+${w.hitBase} k${w.k}@${w.crit} D+${w.db}$bulletNote"
            }.toMutableList()
            if (hasFireBreath) {
                weaponLabels.add("🔥 練技【ファイアブレス】（射程1 / エリア5体 威力10+知B）")
            }
            StyledChoiceDialog.Builder(this)
                .setTitle("${u.name} の使用武器・攻撃手段")
                .setItems(weaponLabels.toTypedArray()) { _, wIdx ->
                    if (hasFireBreath && wIdx == u.weaponOptions.size) {
                        showFireBreathAreaPicker(u)
                    } else {
                        u.selectedWeaponIndex = wIdx
                        showAttackTargetAndDeclPicker(u, triggerMultiActionAfter = false)
                    }
                }.show()
        } else {
            showAttackTargetAndDeclPicker(u, triggerMultiActionAfter = false)
        }
    }

    private fun showFireBreathAreaPicker(u: CombatUnit) {
        if (engine.isExpertCombatMode) {
            val res = engine.performEnhancerFireBreath(u, BasicArea.FRONTLINE)
            if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
            else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
            refreshUi()
            return
        }
        val areas = listOf(BasicArea.FRONTLINE, BasicArea.ENEMY_BACK, BasicArea.ALLY_BACK)
            .filter { abs(it.ordinal - u.area.ordinal) <= 1 && engine.activeEnemies().any { e -> e.area == it } }
        if (areas.isEmpty()) {
            Toast.makeText(this, "射程内に敵がいるエリアがありません", Toast.LENGTH_SHORT).show()
            return
        }
        StyledChoiceDialog.Builder(this)
            .setTitle("【ファイアブレス】を放つエリア")
            .setItems(areas.map { "${it.label} (敵${engine.activeEnemies().count { e -> e.area == it }}体)" }.toTypedArray()) { _, idx ->
                val res = engine.performEnhancerFireBreath(u, areas[idx])
                if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                refreshUi()
            }.show()
    }

    private fun showAttackTargetAndDeclPicker(u: CombatUnit, triggerMultiActionAfter: Boolean) {
        val w = u.currentWeapon()
        val bullet = if (w.attackKind == "gun") u.loadedBullet else null

        // 回復弾装填中は味方を対象選択
        if (bullet != null && bullet.isHeal) {
            val allies = engine.allies()
            StyledChoiceDialog.Builder(this)
                .setTitle("回復弾【${bullet.magicName}】の対象味方")
                .setItems(allies.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, idx ->
                    val res = engine.performWeaponAttack(u, allies[idx], 0)
                    if (res !in listOf("HIT", "MISS", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }.show()
            return
        }

        val enemies = engine.activeEnemies()
        val declFeats = engine.availableAttackDeclarationFeats(u)
        val hasMultiAction = u.hasFeat("マルチアクション") && w.attackKind == "melee" &&
            u.movedThisTurn != MoveType.NORMAL && engine.getUsableMagicsForUnit(u).isNotEmpty() && !triggerMultiActionAfter

        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 16, 36, 4)
        }

        var chosenDecl = u.selectedDeclFeat
        var cbMultiRef: CheckBox? = null

        if (declFeats.isNotEmpty()) {
            val tvDecl = TextView(this).apply {
                text = "宣言特技: ${chosenDecl.ifBlank { "なし（タップで切替）" }}"
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(this@CombatActivity, R.color.accent_amber))
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(24, 16, 24, 16)
                setOnClickListener {
                    val opts = (listOf("宣言なし") + declFeats).toTypedArray()
                    StyledChoiceDialog.Builder(this@CombatActivity)
                        .setTitle("宣言する戦闘特技（習得済みのみ）")
                        .setItems(opts) { _, dIdx ->
                            chosenDecl = if (dIdx == 0) "" else declFeats[dIdx - 1]
                            u.selectedDeclFeat = chosenDecl
                            text = "宣言特技: ${chosenDecl.ifBlank { "なし（タップで切替）" }}"
                        }.show()
                }
            }
            headerBox.addView(tvDecl)
        }

        if (hasMultiAction) {
            val cbMulti = CheckBox(this).apply {
                text = "《マルチアクション》宣言（近接攻撃に続けて魔法を行使）"
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(this@CombatActivity, R.color.text_primary))
            }
            headerBox.addView(cbMulti)
            cbMultiRef = cbMulti
        }

        val labels = enemies.map {
            val reachErr = engine.canWeaponReach(u, it, w)
            val mark = if (reachErr == null) "○" else "×"
            val locInfo = if (engine.isExpertCombatMode) {
                val dm = ExpertCombatRules.unitDistanceCeil(u, it, engine.expertSkirmishAreas)
                val wRangeStr = if (w.attackKind == "melee") "近接0m" else "射程${w.rangeMeters}m"
                "${engine.unitLocationLabel(it)} 距離:${dm}m/$wRangeStr"
            } else it.area.label
            val errHint = if (reachErr != null && engine.isExpertCombatMode) "（${reachErr.take(24)}…）" else ""
            "$mark ${it.name} [$locInfo] ${it.hpSummary()}$errHint"
        }.toTypedArray()

        val titleBullet = if (bullet != null) "【${bullet.magicName}】" else if (u.use2dFlatDamage) "2d+${w.db}" else "k${w.k}@${w.crit}"
        val builder = StyledChoiceDialog.Builder(this)
            .setTitle("${u.name} の攻撃対象（${w.name} $titleBullet）")
        if (headerBox.childCount > 0) builder.setView(headerBox)

        builder.setItems(labels) { _, which ->
            val target = enemies[which]
            val useMulti = cbMultiRef?.isChecked == true
            val isMelee = w.attackKind == "melee"
            val liveParts = target.parts.mapIndexedNotNull { i, p -> if (!p.isDefeated) Pair(i, p) else null }

            fun executeOnPart(partIndex: Int) {
                val res = engine.performWeaponAttack(
                    attacker = u,
                    intendedTarget = target,
                    targetPartIdx = partIndex,
                    declarationFeat = chosenDecl,
                    consumeTurnAction = !useMulti
                )
                if (res !in listOf("HIT", "MISS", "FUMBLE")) {
                    Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    refreshUi()
                    return
                }
                if (useMulti && engine.phase != CombatPhase.FINISHED && !u.isDefeated()) {
                    engine.log("  ⚡ 《マルチアクション》後半：続けて魔法を行使してください！")
                    refreshUi()
                    showMagicDialog(fromMultiAction = true)
                } else {
                    if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }
            }

            if (liveParts.size <= 1) {
                executeOnPart(liveParts.firstOrNull()?.first ?: 0)
            } else {
                val partLabels = liveParts.map { (pIdx, p) ->
                    val obsErr = engine.canTargetPartWithObstacle(u, target, pIdx, isMelee)
                    val prefix = if (obsErr == null) "○" else "⛔攻撃障害 "
                    "$prefix${p.name} (HP ${p.currentHp}/${p.maxHp} / 防護${p.defPoint})"
                }.toTypedArray()
                StyledChoiceDialog.Builder(this)
                    .setTitle("${target.name} の狙う部位を選択")
                    .setItems(partLabels) { _, pChoice ->
                        val chosenPartIdx = liveParts[pChoice].first
                        val obsErr = engine.canTargetPartWithObstacle(u, target, chosenPartIdx, isMelee)
                        if (obsErr != null) {
                            Toast.makeText(this, obsErr, Toast.LENGTH_LONG).show()
                        } else {
                            executeOnPart(chosenPartIdx)
                        }
                    }.show()
            }
        }
        builder.setNegativeButton("キャンセル", null)
        builder.show()
    }

    private var battleRewardAwarded: Boolean = false
    private val lastTargetIdByCaster = mutableMapOf<String, String>()

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    // =========================================================================
    // キャラクター別の魔法使用履歴ストア（前ターン・前の戦闘を跨いで永続記憶）
    // =========================================================================
    private fun magicHistoryPrefs() = getSharedPreferences("sw25_magic_history", MODE_PRIVATE)

    private fun casterHistoryKey(u: CombatUnit): String =
        u.sheetId.ifBlank { "name_${u.name}" }

    private fun loadRecentMagicIds(u: CombatUnit): List<String> {
        val raw = magicHistoryPrefs().getString("recent_${casterHistoryKey(u)}", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun recordRecentMagicUse(u: CombatUnit, magic: MasterMagic, targetUnitId: String? = null) {
        val key = casterHistoryKey(u)
        val current = loadRecentMagicIds(u).toMutableList()
        current.remove(magic.id)
        current.add(0, magic.id)
        val arr = JSONArray()
        current.take(6).forEach { arr.put(it) }
        magicHistoryPrefs().edit().putString("recent_$key", arr.toString()).apply()
        if (!targetUnitId.isNullOrBlank()) {
            lastTargetIdByCaster[key] = targetUnitId
        }
    }

    private enum class MagicRoleTab(val label: String) {
        MAIN("★主力"),
        ATTACK("🔥攻撃"),
        BUFF("🛡補助"),
        HEAL("💚回復"),
        ALL("すべて")
    }

    private fun classifyMagicRole(m: MasterMagic): MagicRoleTab {
        val clean = m.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        return when {
            engine.isPureHealingMagic(m) || clean in setOf(
                "アウェイクン", "サニティ", "キュア・ポイズン", "キュア・ディジーズ", "リフレッシュ",
                "トランスファー・マナポイント", "ナチュラルパワー", "ナチュラルパワーII", "ナチュラルパワーⅡ", "ソウルイーター"
            ) -> MagicRoleTab.HEAL
            engine.isOffensiveCombatMagic(m) || clean in setOf("スティール・マインド", "マナ・シンク") -> MagicRoleTab.ATTACK
            m.isAuxiliaryMagic || m.target.contains("弾丸") || m.target == "術者" || m.resistance == "任意" -> MagicRoleTab.BUFF
            else -> MagicRoleTab.ALL
        }
    }

    private fun shortSchoolGroupLabel(m: MasterMagic): String = when {
        m.skillCategory.contains("真語") -> "真語"
        m.skillCategory.contains("操霊") -> "操霊"
        m.skillCategory.contains("深智") -> "深智"
        m.skillCategory.contains("神聖") -> "神聖"
        m.skillCategory.contains("魔動機") -> "魔動機"
        m.skillCategory.contains("妖精") -> "妖精"
        m.skillCategory.contains("森羅") -> "森羅"
        m.skillCategory.contains("召異") -> "召異"
        else -> m.skillCategory.take(3)
    }

    /**
     * 戦闘向け「★主力」タブ抽出：
     * 各系統の上位ランク攻撃魔法（単体＋範囲）＋▶▶補助動作魔法＋上位バフ／回復魔法を高ランク優先で自動厳選
     */
    private fun filterMainBattleMagics(allUsable: List<MasterMagic>): List<MasterMagic> {
        val selected = LinkedHashSet<String>()
        val bySchool = allUsable.groupBy { shortSchoolGroupLabel(it) }

        for ((_, list) in bySchool) {
            val attacks = list.filter { classifyMagicRole(it) == MagicRoleTab.ATTACK }
                .sortedWith(compareByDescending<MasterMagic> { it.level }.thenByDescending { it.k ?: 0 })
            val singleAttacks = attacks.filter { !it.target.contains("エリア") && !it.target.contains("すべて") && !it.rangeShape.contains("貫通") }
            val areaAttacks = attacks.filter { it.target.contains("エリア") || it.target.contains("すべて") || it.rangeShape.contains("貫通") }
            singleAttacks.take(3).forEach { selected.add(it.id) }
            areaAttacks.take(2).forEach { selected.add(it.id) }

            val auxBuffs = list.filter { it.isAuxiliaryMagic || it.target.contains("弾丸") }
                .sortedByDescending { it.level }
            auxBuffs.take(4).forEach { selected.add(it.id) }

            val mainBuffs = list.filter { !it.isAuxiliaryMagic && classifyMagicRole(it) == MagicRoleTab.BUFF }
                .sortedByDescending { it.level }
            mainBuffs.take(3).forEach { selected.add(it.id) }

            val heals = list.filter { classifyMagicRole(it) == MagicRoleTab.HEAL }
                .sortedByDescending { it.level }
            heals.take(2).forEach { selected.add(it.id) }
        }

        val out = allUsable.filter { it.id in selected }
        return out.ifEmpty { allUsable }.sortedWith(
            compareByDescending<MasterMagic> { it.level }
                .thenBy { if (classifyMagicRole(it) == MagicRoleTab.ATTACK) 0 else if (it.isAuxiliaryMagic) 1 else 2 }
                .thenBy { it.name }
        )
    }

    // =========================================================================
    // 魔法コマンド（文字入力不要・高ランク優先・前ターン/前戦闘リピート記憶・用途タブ式UI）
    // =========================================================================
    private fun showMagicDialog(fromMultiAction: Boolean = false, isPrep: Boolean = false) {
        val u = engine.activeUnit() ?: return
        if (!isPrep && u.companionType == "fellow") {
            showFellow1d6TurnDialog(u)
            return
        }
        var usableAll = engine.getUsableMagicsForUnit(u, query = "", onlyPrep = isPrep)
        if (usableAll.isEmpty()) {
            val msg = if (isPrep) "${u.name} が戦闘準備(△)で行使可能な習得魔法はありません"
            else "${u.name} が習得している魔法はありません"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            if (fromMultiAction) {
                engine.consumeMainAction(u)
                if (u.hasActed) engine.finishCurrentUnitTurn()
                refreshUi()
            }
            return
        }

        val colorBgCard = Color.parseColor("#1E2433")
        val colorBgRepeat = Color.parseColor("#172B3A")
        val colorTabActive = ContextCompat.getColor(this, R.color.accent_blue)
        val colorTabInactive = ContextCompat.getColor(this, R.color.surface_input)
        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colorAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(this, R.color.accent_red)

        var currentTab = if (isPrep) MagicRoleTab.ALL else MagicRoleTab.MAIN
        var selectedSchool = "全系統"
        var searchQuery = ""
        var activeDialog: AlertDialog? = null

        val availMpPlusCrystal = u.primaryPart().currentMp + u.manaCrystals.sum()
        val crystalText = if (u.manaCrystals.isNotEmpty()) " + 石(${u.manaCrystals.joinToString("+")})" else ""

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(6))
        }

        // ヘッダー行：残MP表示 ＋ 任意タップ検索トグル（デフォルト非表示でキーボード誤起動防止）
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvMpInfo = TextView(this).apply {
            text = "残MP: ${u.primaryPart().currentMp}/${u.primaryPart().maxMp}$crystalText"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorGreen)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val etSearch = EditText(this).apply {
            hint = "魔法名・効果で絞り込み"
            textSize = 12f
            setSingleLine(true)
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(34)
            ).apply { topMargin = dp(4) }
        }
        val btnToggleSearch = TextView(this).apply {
            text = "🔍絞り込み"
            textSize = 10.5f
            setTextColor(colorSecondary)
            setBackgroundResource(R.drawable.bg_stepper_btn)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                val show = etSearch.visibility != View.VISIBLE
                etSearch.visibility = if (show) View.VISIBLE else View.GONE
                if (!show && etSearch.text.isNotEmpty()) {
                    etSearch.setText("")
                }
            }
        }
        headerRow.addView(tvMpInfo)
        headerRow.addView(btnToggleSearch)
        root.addView(headerRow)
        root.addView(etSearch)

        var renderSpellCards: () -> Unit = {}

        // フェアリーテイマーLv3以上：妖精契約パターン（4系統/3系統/全系統）をその場で切替＆即リスト更新
        if (u.skillLv("lvFai") >= 3) {
            val modes = listOf("4系統", "3系統", "全系統")
            val btnContract = TextView(this).apply {
                fun updateLabel(): String {
                    val (eR, sR) = engine.fairyContractMaxRanks(u.skillLv("lvFai"), u.fairyContractMode)
                    return "🧚 妖精契約: ${u.fairyContractMode}（属性${eR}ランク${if (sR > 0) " / 特殊${sR}ランク" else ""}）タップで切替"
                }
                text = updateLabel()
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorAmber)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(8), dp(5), dp(8), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
                setOnClickListener {
                    val nextIdx = (modes.indexOf(u.fairyContractMode) + 1) % modes.size
                    u.fairyContractMode = modes[nextIdx]
                    text = updateLabel()
                    usableAll = engine.getUsableMagicsForUnit(u, query = "", onlyPrep = isPrep)
                    renderSpellCards()
                }
            }
            root.addView(btnContract)
        }

        // ==================== 1. 前回・最近使った魔法リピート枠（ターン・戦闘を跨いで記憶） ====================
        val repeatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        root.addView(repeatContainer)

        fun rebuildRepeatSection() {
            repeatContainer.removeAllViews()
            val byId = usableAll.associateBy { it.id }
            val recents = loadRecentMagicIds(u).mapNotNull { byId[it] }
            if (recents.isEmpty()) {
                repeatContainer.visibility = View.GONE
                return
            }
            repeatContainer.visibility = View.VISIBLE

            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(colorBgRepeat)
                setPadding(dp(8), dp(6), dp(8), dp(6))
            }
            box.addView(TextView(this).apply {
                text = "🔁 前回・最近使った魔法（ワンタップ再行使）"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorAmber)
            })

            val primarySpell = recents.first()
            val pSk = engine.magicSkillKeyFor(primarySpell)
            val pMp = engine.calcAdjustedMpCost(u, primarySpell.mpCost ?: 0, pSk)
            val pBadge = engine.describeMagicFormulaBadge(primarySpell, u)

            val topActionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            val btnRepeatMain = TextView(this).apply {
                text = "▶ 【${primarySpell.name}】 (MP$pMp) $pBadge"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setBackgroundColor(colorTabActive)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeDialog?.dismiss()
                    promptMagicTargetAndCast(u, primarySpell, isPrep = isPrep)
                }
            }
            topActionRow.addView(btnRepeatMain)

            // 直前の対象（または唯一の有効敵）が生存していれば「⚡同対象へ即行使」1タップボタンを表示
            val savedTargetId = lastTargetIdByCaster[casterHistoryKey(u)]
            val wantAllies = primarySpell.summary.contains("回復") || primarySpell.resistance == "任意" || primarySpell.name == "アウェイクン"
            val validPool = if (wantAllies) engine.allies() else engine.activeEnemies()
            val quickTarget = when {
                primarySpell.target.contains("弾丸") || primarySpell.target == "術者" || primarySpell.rangeShape.startsWith("術者") -> u
                savedTargetId != null -> validPool.firstOrNull { it.id == savedTargetId && it.isActiveOnField() }
                validPool.size == 1 -> validPool.first()
                else -> null
            }
            if (quickTarget != null && quickTarget != u && !isPrep) {
                val btnQuickSame = TextView(this).apply {
                    text = "⚡${quickTarget.name.take(5)}へ即"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.parseColor("#16A34A"))
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(4) }
                    setOnClickListener {
                        activeDialog?.dismiss()
                        recordRecentMagicUse(u, primarySpell, quickTarget.id)
                        val res = engine.castMagic(u, primarySpell, quickTarget, isPrep = false)
                        if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this@CombatActivity, res, Toast.LENGTH_LONG).show()
                        else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                        refreshUi()
                    }
                }
                topActionRow.addView(btnQuickSame)
            }
            box.addView(topActionRow)

            // 履歴2〜4件目のクイックチップ行
            val subRecents = recents.drop(1).take(3)
            if (subRecents.isNotEmpty()) {
                val subScroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                val subRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (rm in subRecents) {
                    val rMp = engine.calcAdjustedMpCost(u, rm.mpCost ?: 0, engine.magicSkillKeyFor(rm))
                    subRow.addView(TextView(this).apply {
                        text = "↺ ${rm.name} (MP$rMp)"
                        textSize = 11f
                        setTextColor(colorPrimary)
                        setBackgroundResource(R.drawable.bg_stepper_btn)
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(4) }
                        setOnClickListener {
                            activeDialog?.dismiss()
                            promptMagicTargetAndCast(u, rm, isPrep = isPrep)
                        }
                    })
                }
                subScroll.addView(subRow)
                box.addView(subScroll)
            }

            repeatContainer.addView(box)
        }

        // ==================== 2. 用途タブ（★主力 / 🔥攻撃 / 🛡補助 / 💚回復 / すべて） ====================
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val tabViews = mutableMapOf<MagicRoleTab, TextView>()
        val shownTabs = if (isPrep) listOf(MagicRoleTab.ALL) else MagicRoleTab.values().toList()
        for (tab in shownTabs) {
            val tv = TextView(this).apply {
                text = tab.label
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(2)
                }
                setOnClickListener {
                    currentTab = tab
                    renderSpellCards()
                }
            }
            tabViews[tab] = tv
            tabBar.addView(tv)
        }
        if (!isPrep) root.addView(tabBar)

        // ==================== 3. 系統チップ（2系統以上習得時のみ表示） ====================
        val schoolScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        val schoolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        schoolScroll.addView(schoolRow)
        root.addView(schoolScroll)

        val tvCountHint = TextView(this).apply {
            textSize = 10.5f
            setTextColor(colorSecondary)
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        root.addView(tvCountHint)

        // ==================== 4. 高ランク順・カード型魔法リスト ====================
        val listScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(330)
            ).apply { topMargin = dp(2) }
        }
        val cardListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listScroll.addView(cardListContainer)
        root.addView(listScroll)

        renderSpellCards = {
            rebuildRepeatSection()

            for ((tab, tv) in tabViews) {
                val active = tab == currentTab
                tv.setBackgroundColor(if (active) colorTabActive else colorTabInactive)
                tv.setTextColor(if (active) Color.WHITE else colorSecondary)
            }

            val schools = usableAll.map { shortSchoolGroupLabel(it) }.distinct()
            if (schools.size >= 2) {
                schoolScroll.visibility = View.VISIBLE
                schoolRow.removeAllViews()
                for (sc in (listOf("全系統") + schools)) {
                    val active = sc == selectedSchool
                    schoolRow.addView(TextView(this).apply {
                        text = sc
                        textSize = 10.5f
                        setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                        setTextColor(if (active) Color.WHITE else colorSecondary)
                        setBackgroundColor(if (active) Color.parseColor("#2563EB") else colorTabInactive)
                        setPadding(dp(9), dp(4), dp(9), dp(4))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(4) }
                        setOnClickListener {
                            selectedSchool = sc
                            renderSpellCards()
                        }
                    })
                }
            } else {
                schoolScroll.visibility = View.GONE
                selectedSchool = "全系統"
            }

            val schoolFiltered = if (selectedSchool == "全系統") usableAll
            else usableAll.filter { shortSchoolGroupLabel(it) == selectedSchool }

            val roleFiltered = when (currentTab) {
                MagicRoleTab.MAIN -> filterMainBattleMagics(schoolFiltered)
                MagicRoleTab.ATTACK -> schoolFiltered.filter { classifyMagicRole(it) == MagicRoleTab.ATTACK }
                    .sortedWith(compareByDescending<MasterMagic> { it.level }.thenByDescending { it.k ?: 0 })
                MagicRoleTab.BUFF -> schoolFiltered.filter { classifyMagicRole(it) == MagicRoleTab.BUFF }
                    .sortedWith(compareByDescending<MasterMagic> { it.isAuxiliaryMagic }.thenByDescending { it.level })
                MagicRoleTab.HEAL -> schoolFiltered.filter { classifyMagicRole(it) == MagicRoleTab.HEAL }
                    .sortedByDescending { it.level }
                MagicRoleTab.ALL -> schoolFiltered.sortedWith(
                    compareByDescending<MasterMagic> { it.level }.thenBy { it.skillCategory }.thenBy { it.name }
                )
            }

            val finalSpells = if (searchQuery.isBlank()) roleFiltered else {
                val q = searchQuery.lowercase()
                roleFiltered.filter {
                    it.name.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.skillCategory.lowercase().contains(q)
                }
            }

            tvCountHint.text = "${currentTab.label}：${finalSpells.size}種（高ランク順・タップで選択）"
            cardListContainer.removeAllViews()

            if (finalSpells.isEmpty()) {
                cardListContainer.addView(TextView(this).apply {
                    text = "該当する魔法がありません（他のタブをタップしてください）"
                    textSize = 12f
                    setTextColor(colorSecondary)
                    setPadding(dp(8), dp(16), dp(8), dp(16))
                })
            } else {
                for (m in finalSpells) {
                    val sk = engine.magicSkillKeyFor(m)
                    val pwr = engine.magicPowerForSkill(u, sk)
                    val mp = engine.calcAdjustedMpCost(u, m.mpCost ?: 0, sk)
                    val canAfford = mp <= availMpPlusCrystal
                    val formulaBadge = engine.describeMagicFormulaBadge(m, u)
                    val auxPrefix = if (m.isAuxiliaryMagic) "▶▶補助 " else if (m.isPrepMagic && isPrep) "△準備 " else ""

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(colorBgCard)
                        setPadding(dp(10), dp(7), dp(10), dp(7))
                        alpha = if (canAfford) 1.0f else 0.55f
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(5) }
                        setOnClickListener {
                            activeDialog?.dismiss()
                            promptMagicTargetAndCast(u, m, isPrep = isPrep)
                        }
                    }

                    val line1 = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    line1.addView(TextView(this).apply {
                        text = "[Lv.${m.level}] "
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(colorAmber)
                    })
                    line1.addView(TextView(this).apply {
                        text = "$auxPrefix${m.name}"
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(colorPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    line1.addView(TextView(this).apply {
                        text = if (canAfford) "MP $mp" else "MP $mp (不足)"
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (canAfford) colorGreen else colorRed)
                    })
                    card.addView(line1)

                    val metaParts = mutableListOf("${m.skillCategory}(魔力$pwr)")
                    if (formulaBadge.isNotEmpty()) metaParts.add(formulaBadge)
                    if (m.rangeShape.isNotBlank()) metaParts.add("射程:${m.rangeShape}")
                    if (m.target.isNotBlank()) metaParts.add("対象:${m.target}")
                    if (m.resistance.isNotBlank() && m.resistance != "なし") metaParts.add("抵抗:${m.resistance}")
                    card.addView(TextView(this).apply {
                        text = metaParts.joinToString("  ")
                        textSize = 10.5f
                        setTextColor(Color.parseColor("#93C5FD"))
                        setPadding(0, dp(2), 0, 0)
                    })

                    card.addView(TextView(this).apply {
                        text = m.summary
                        textSize = 11f
                        setTextColor(colorSecondary)
                        setPadding(0, dp(1), 0, 0)
                    })

                    cardListContainer.addView(card)
                }
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString()?.trim().orEmpty()
                renderSpellCards()
            }
        })

        renderSpellCards()

        activeDialog = AlertDialog.Builder(this)
            .setTitle("✨ ${u.name} の魔法を選択")
            .setView(root)
            .setNegativeButton("キャンセル") { _, _ ->
                if (fromMultiAction) {
                    engine.consumeMainAction(u)
                    if (u.hasActed) engine.finishCurrentUnitTurn()
                    refreshUi()
                }
            }
            .create()
        activeDialog?.show()
    }

    private fun promptMagicTargetAndCast(caster: CombatUnit, magic: MasterMagic, isPrep: Boolean) {
        // 術者自身・弾丸装填は対象選択不要で即時発動！
        if (magic.target.contains("弾丸") || magic.target == "術者" || magic.rangeShape.startsWith("術者")) {
            recordRecentMagicUse(caster, magic, caster.id)
            val res = engine.castMagic(caster, magic, caster, isPrep = isPrep)
            if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
            else if (!isPrep && caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
            refreshUi()
            return
        }

        val wantAllies = magic.summary.contains("回復") || magic.resistance == "任意" || magic.name == "アウェイクン"
        val rawCandidates = if (wantAllies) engine.allies() else engine.activeEnemies()
        if (rawCandidates.isEmpty()) return

        // 前回狙った対象が生存していれば先頭に並べて連続選択しやすくする
        val lastTid = lastTargetIdByCaster[casterHistoryKey(caster)]
        val candidates = if (lastTid != null) {
            rawCandidates.sortedByDescending { it.id == lastTid }
        } else rawCandidates

        val canExpandCount = !isPrep && !magic.isAuxiliaryMagic &&
            !magic.target.contains("エリア") && !magic.target.contains("すべて") &&
            (caster.hasFeat("魔法拡大/数") || caster.hasFeat("魔法拡大／数") || caster.hasFeat("魔法拡大すべて")) &&
            candidates.size >= 2

        if (canExpandCount) {
            val checked = BooleanArray(candidates.size) { it == 0 }
            val names = candidates.map {
                val mark = if (it.id == lastTid) "★前回 " else ""
                val distTag = if (engine.isExpertCombatMode) {
                    " ${engine.unitLocationLabel(it)} 距離:${ExpertCombatRules.unitDistanceCeil(caster, it, engine.expertSkirmishAreas)}m"
                } else " [${it.area.label}]"
                "$mark${it.name}$distTag ${it.hpSummary()}"
            }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("【${magic.name}】対象選択（《魔法拡大/数》複数選択可）")
                .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton("行使") { _, _ ->
                    val picked = candidates.filterIndexed { idx, _ -> checked[idx] }
                    if (picked.isEmpty()) return@setPositiveButton
                    recordRecentMagicUse(caster, magic, picked.first().id)
                    val res = engine.castMagic(
                        caster = caster,
                        magic = magic,
                        target = picked.first(),
                        extraTargets = picked.drop(1),
                        isPrep = isPrep
                    )
                    if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (!isPrep && caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }
                .setNegativeButton("キャンセル", null)
                .show()
        } else {
            if (engine.isExpertCombatMode && !isPrep) {
            promptExpert2dMagicTargetAndCast(caster, magic, candidates, lastTid)
            return
        }
        val labels = candidates.map {
                val mark = if (it.id == lastTid) "★前回対象 " else ""
                "$mark${it.name} [${engine.unitLocationLabel(it)}] ${it.hpSummary()}"
            }.toTypedArray()
            StyledChoiceDialog.Builder(this)
                .setTitle("【${magic.name}】の対象を選択")
                .setItems(labels) { _, tIdx ->
                    val chosenTarget = candidates[tIdx]
                    recordRecentMagicUse(caster, magic, chosenTarget.id)
                    val res = engine.castMagic(caster, magic, chosenTarget, isPrep = isPrep)
                    if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (!isPrep && caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }.show()
        }
    }

    /**
     * 戦闘終了後の獲得経験点（魔物撃破分）・戦利品換金Gを参加PCへ一括付与＆増減ログ記帳するダイアログ
     * （※ピンゾロ経験点 +50 EXP は発生時点で既に各PCへ自動反映済み）
     */
    private fun showBattleRewardSettlementDialog() {
        if (battleRewardAwarded) {
            Toast.makeText(this, "この戦闘の報酬は既に反映済みです", Toast.LENGTH_SHORT).show()
            return
        }
        val validPcs = engine.allies().filter { it.sheetId.isNotBlank() && it.companionType.isEmpty() }.distinctBy { it.sheetId }
        val rewardFellowCount = engine.allies().count { it.companionType == "fellow" && it.fellowProfile?.wantsReward == true }
        if (validPcs.isEmpty()) {
            Toast.makeText(this, "保存済みキャラクターシートと連動した味方PCがいません", Toast.LENGTH_SHORT).show()
            return
        }
        val defeated = engine.enemies().filter { it.isDefeated() }
        val monsterExpHint = defeated.sumOf { it.level * 10 * it.parts.size.coerceAtLeast(1) }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        box.addView(TextView(this).apply {
            text = "※ピンゾロ(1ゾロ)ボーナス（今回の戦闘計 +${engine.bonusExpFromFumble} 点）は発生時に各PCへ自動反映・ログ記録済みです。\n撃破魔物(${defeated.size}体)分の獲得EXPや戦利品売却Gを各PC（${validPcs.size}名${if (rewardFellowCount > 0) "＋報酬希望フェロー${rewardFellowCount}名" else ""}）へ精算できます。"
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(this@CombatActivity, R.color.text_secondary))
        })
        val payloadSuggestExp = activeWorldPayload?.suggestedExpPerPc?.takeIf { it > 0 } ?: monsterExpHint
        val payloadSuggestGold = activeWorldPayload?.suggestedGoldPerPc ?: 0
        val etAddExp = EditText(this).apply {
            hint = "1人あたり追加獲得EXP（例: $payloadSuggestExp）"
            setText(payloadSuggestExp.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val etAddGold = EditText(this).apply {
            hint = "1人あたり戦利品分配G（例: 200）"
            setText(payloadSuggestGold.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val etMemo = EditText(this).apply {
            hint = "ログ理由メモ"
            val enemySummary = defeated.groupBy { it.name.trimEnd { c -> c in 'A'..'Z' } }
                .entries.joinToString("・") { "${it.key}×${it.value.size}" }.ifBlank { "戦闘報酬" }
            val defaultMemo = activeWorldPayload?.title ?: "戦闘勝利（$enemySummary）"
            setText(defaultMemo)
        }
        box.addView(TextView(this).apply { text = "追加獲得経験点 (EXP / 1人あたり)"; textSize = 11f; setPadding(0, dp(8), 0, 0) })
        box.addView(etAddExp)
        box.addView(TextView(this).apply { text = "戦利品・報酬金 (G / 1人あたり)"; textSize = 11f; setPadding(0, dp(6), 0, 0) })
        box.addView(etAddGold)
        box.addView(TextView(this).apply { text = "履歴ログ記載メモ"; textSize = 11f; setPadding(0, dp(6), 0, 0) })
        box.addView(etMemo)

        AlertDialog.Builder(this)
            .setTitle("🏆 戦闘報酬をキャラクターへ反映")
            .setView(box)
            .setPositiveButton("反映して記録") { _, _ ->
                val addExp = etAddExp.text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
                val addGold = etAddGold.text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
                val memo = etMemo.text.toString().trim().ifBlank { "戦闘報酬" }
                if (addExp == 0 && addGold == 0) {
                    Toast.makeText(this, "加算するEXPまたはGを入力してください", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                var updatedCount = 0
                val bonusHonor = activeWorldPayload?.suggestedHonor ?: 0
                for (pc in validPcs) {
                    val saved = CharacterRepository.recordBattleReward(this, pc.sheetId, addExp, addGold, memo)
                    if (saved != null) {
                        if (bonusHonor > 0) {
                            CharacterRepository.upsert(this, saved.copy(honor = saved.honor + bonusHonor))
                        }
                        updatedCount++
                    }
                }
                battleRewardAwarded = true
                engine.log("🏆 参加PC ${updatedCount}名へ戦闘報酬（EXP +$addExp / 所持金 +${addGold}G）を反映し履歴ログへ保存しました！")
                Toast.makeText(this, "${updatedCount}名のシートへ報酬を保存しました", Toast.LENGTH_SHORT).show()
                refreshUi()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    // =========================================================================
    // 練技・呪歌/終律・賦術・相域・鼓咆/陣率・騎芸・宣言・消耗品 統合メニュー（習得済みのみ厳密表示！）
    // =========================================================================
    private fun showSubActionMenuFor(u: CombatUnit, isPrep: Boolean) {
        val entries = mutableListOf<Pair<String, () -> Unit>>()

        // 1. 習得済みの【練技】（エンハンサーLv分のみ厳密表示）
        for (art in u.learnedEnhancerArts) {
            val clean = art.name.removePrefix("【").removeSuffix("】").trim()
            val mp = engine.calcAdjustedMpCost(u, if (u.hasFeat("練体の極意")) 2 else 3, null)
            entries.add("▶▶ 練技【$clean】(MP$mp) - ${art.summary}" to {
                val res = engine.useEnhancerArt(u, clean, isPrep = isPrep)
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                refreshUi()
            })
        }

        // 2. △戦闘準備で使える習得魔法
        if (isPrep) {
            val prepMagics = engine.getUsableMagicsForUnit(u, onlyPrep = true)
            if (prepMagics.isNotEmpty()) {
                entries.add("✨ △戦闘準備魔法を選択（${prepMagics.size}種）" to {
                    val prevActive = engine.activeUnitId
                    engine.activeUnitId = u.id
                    showMagicDialog(fromMultiAction = false, isPrep = true)
                    engine.activeUnitId = prevActive
                })
            }
        }

        // 3. 習得済みの【呪歌・終律】（バード：戦闘中のみ）
        if (!isPrep && u.learnedSongs.isNotEmpty()) {
            for (song in u.learnedSongs) {
                val clean = song.name.removePrefix("【").removeSuffix("】").trim()
                val tag = if (song.artType == "終律") "🎵 終律" else "♪ 呪歌"
                entries.add("$tag【$clean】[主動作 / 楽素↑${u.upbeat}↓${u.calm}♡${u.charm}]\n  ${song.summary}" to {
                    val needTarget = song.artType == "終律"
                    if (!needTarget) {
                        val res = engine.performBardArt(u, song, null)
                        if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                        else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                        refreshUi()
                    } else {
                        val isHeal = clean.contains("夏の生命") || clean.contains("秋の実り") || clean.contains("草原の息吹") || clean.contains("華の宴") || clean.contains("蒼月の光") || clean.contains("白日の暖")
                        val cands = if (isHeal) engine.allies() else engine.activeEnemies()
                        StyledChoiceDialog.Builder(this)
                            .setTitle("【$clean】の中心対象を選択")
                            .setItems(cands.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, idx ->
                                val res = engine.performBardArt(u, song, cands[idx])
                                if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                                else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                refreshUi()
                            }.show()
                    }
                })
            }
            if (!isPrep && u.bardPets.isNotEmpty() && u.petSongsRemainingToday > 0) {
                val compatSongs = u.learnedSongs.filter { it.artType != "終律" && engine.compatiblePetsForSong(it).any { p -> p in u.bardPets } }
                if (compatSongs.isNotEmpty()) {
                    entries.add("🐦 [補助] バード用ペット（${u.bardPets.joinToString("・")}）に呪歌を引き継がせる（残${u.petSongsRemainingToday}曲）" to {
                        StyledChoiceDialog.Builder(this)
                            .setTitle("🐦 ペットに継続歌唱させる呪歌を選択（最大3分・楽素減衰防止）")
                            .setItems(compatSongs.map { s -> "【${s.name}】（対応:${engine.compatiblePetsForSong(s).joinToString("・")}）" }.toTypedArray()) { _, sIdx ->
                                val res = engine.delegateSongToBardPet(u, compatSongs[sIdx])
                                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                                refreshUi()
                            }.show()
                    })
                }
            }
        }

        // 4. 習得済みの【賦術】（アルケミスト）
        for (alcArt in u.learnedAlchemyArts) {
            val clean = alcArt.name.removePrefix("【").removeSuffix("】").trim()
            entries.add("⚗ 賦術【$clean】 - ${alcArt.summary}" to {
                showAlchemyExecutionDialog(u, alcArt, isPrep)
            })
        }

        // 5. ジオマンサー【ジオグラフ展開/収納 ＆ 習得相域】
        if (!isPrep && u.skillLv("lvGeo") > 0) {
            val geoState = if (u.geographDeployed) "収納する（現在展開中: 天${u.myakuTen}/地${u.myakuChi}/人${u.myakuJin}）"
            else "展開する（〈${u.geographName.ifBlank { "ジオグラフ未所持" }}〉）"
            entries.add("☯ [補助] 〈ジオグラフ〉を$geoState" to {
                val res = engine.toggleGeograph(u)
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                refreshUi()
            })
            if (u.geographDeployed) {
                if (!u.shunmyakuUsedThisTurn && (u.shunmyaku1Count > 0 || u.shunmyaku2Count > 0)) {
                    entries.add("📿 [補助] 〈瞬脈の念珠〉を砕いて命脈点を即座に得る（+1:${u.shunmyaku1Count}個 / +2:${u.shunmyaku2Count}個）" to {
                        val opts = mutableListOf<Pair<String, () -> Unit>>()
                        for (asp in listOf("天", "地", "人")) {
                            if (u.shunmyaku1Count > 0) {
                                opts.add("〈瞬脈の念珠（+1）〉で「$asp」の命脈点+1" to {
                                    val r = engine.breakShunmyakuBead(u, asp, false)
                                    if (r != "OK") Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                                    refreshUi()
                                })
                            }
                            if (u.shunmyaku2Count > 0) {
                                opts.add("〈瞬脈の念珠（+2）〉で「$asp」の命脈点+2" to {
                                    val r = engine.breakShunmyakuBead(u, asp, true)
                                    if (r != "OK") Toast.makeText(this, r, Toast.LENGTH_LONG).show()
                                    refreshUi()
                                })
                            }
                        }
                        StyledChoiceDialog.Builder(this)
                            .setTitle("📿 〈瞬脈の念珠〉使用（1手番1回・MA p.13）")
                            .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                            .show()
                    })
                }
                for (gArt in u.learnedGeomancyArts) {
                    val clean = gArt.name.removePrefix("【").removeSuffix("】").trim()
                    entries.add("☯ 相域【$clean】[補助] - ${gArt.summary}" to {
                        showGeomancyPointsDialog(u, gArt)
                    })
                }
            }
        }

        // 6. ウォーリーダー【習得鼓咆・陣率】
        if (!isPrep && u.learnedWarleaderArts.isNotEmpty()) {
            for (wArt in u.learnedWarleaderArts) {
                val clean = wArt.name.removePrefix("【").removeSuffix("】").trim()
                val block = if (wArt.artType == "鼓咆") engine.checkKohoUsableReason(u, wArt) else null
                val prefix = if (block == null) "🚩 ${wArt.artType}" else "⛔ ${wArt.artType}"
                val sub = block ?: wArt.summary
                entries.add("$prefix【$clean】(陣気:${u.jinki})\n  $sub" to {
                    val res = engine.useWarleaderArt(u, wArt)
                    if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    refreshUi()
                })
            }
            if (u.hasGloryEmblem && !u.gloryEmblemUsedThisBattle) {
                entries.add("🎖 [補助] 〈栄誉の軍師徽章〉起動（5ランク鼓咆2体以上適用中に戦闘中1回：陣気+2）" to {
                    val res = engine.useGloryWarleaderEmblem(u)
                    if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    refreshUi()
                })
            }
            if (u.hasWarBannerEmblem && !u.hasActed) {
                entries.add("🚩⚔ [主動作] 〈戦旗章〉戦旗鼓舞（3〜5ランク鼓咆2体以上適用中：陣気+1）" to {
                    val res = engine.useWarBannerInspire(u)
                    if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                })
            }
        }

        // 7. ライダー【騎乗切替 ＆ 習得騎芸】
        if (u.skillLv("lvRid") > 0) {
            entries.add("🐎 [補助] ${if (u.isMounted) "下馬する（現在:騎乗中）" else "騎乗する（現在:下馬）"}" to {
                engine.toggleMountState(u)
                refreshUi()
            })
            if (!isPrep && u.isMounted) {
                for (rArt in u.learnedRidingArts) {
                    val clean = rArt.name.removePrefix("【").removeSuffix("】").trim()
                    if (clean in setOf("威嚇", "限界駆動", "騎乗指揮", "チャージ", "トランプル")) {
                        entries.add("🐎 騎芸【$clean】 - ${rArt.summary}" to {
                            val res = engine.useRidingArt(u, rArt)
                            if (res !in listOf("OK", "HIT", "MISS", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                            else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                            refreshUi()
                        })
                    }
                }
            }
        }

        if (!isPrep && u.companionType == "fellow") {
            showFellow1d6TurnDialog(u)
            return
        }

        // 7.1 モンストラスロア：デーモンルーラー【異界の門】魔神召喚・魔神行動表1d6・送還判定（ML p.26〜46）
        val demLvForMenu = u.skillLv("lvDem")
        if (!isPrep && demLvForMenu > 0) {
            val curDemon = u.activeSummonedDemon
            if (curDemon == null) {
                entries.add("🚪 [主動作] 【異界の門】魔神を召喚する（Lv.${(demLvForMenu + 2).coerceAtMost(16)}まで選択可）" to {
                    showDemonSummonPickerDialog(u)
                })
            } else {
                if (!u.demonActedThisRound) {
                    entries.add("🎲 [魔神使役] 召喚魔神『${curDemon.name}(Lv.${curDemon.level})』の1d6魔神行動表を振る" to {
                        showSummonedDemon1d6Dialog(u, curDemon)
                    })
                }
                entries.add("🔮 [送還] 召喚中の魔神『${curDemon.name}(Lv.${curDemon.level})』を送還する（MP返還）" to {
                    showSummonedDemonDismissDialog(u, curDemon)
                })
            }
        }

        // 7.2 騎獣・ゴーレム固有特殊能力（火炎ブレス・電光・氷雪ブレス・テイルスイング・渾身攻撃・レーザーガン等）
        if (!isPrep && (u.companionType == "golem" || u.companionType == "mount" || u.companionType == "undead")) {
            for (ca in engine.availableCompanionSpecialActions(u)) {
                entries.add(ca.label to {
                    when {
                        ca.needsEnemyTarget -> {
                            val foes = engine.activeEnemies()
                            if (foes.isEmpty()) {
                                Toast.makeText(this, "対象の敵がいません", Toast.LENGTH_SHORT).show()
                            } else {
                                StyledChoiceDialog.Builder(this)
                                    .setTitle("対象を選択")
                                    .setItems(foes.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, fIdx ->
                                        val res = engine.executeCompanionSpecialAction(u, ca.key, targetEnemy = foes[fIdx])
                                        if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                                        else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                        refreshUi()
                                    }.show()
                            }
                        }
                        ca.needsAreaTarget -> {
                            val areas = listOf(BasicArea.FRONTLINE, BasicArea.ENEMY_BACK, BasicArea.ALLY_BACK)
                                .filter { a -> engine.activeEnemies().any { it.area == a } }
                            if (areas.isEmpty()) {
                                Toast.makeText(this, "敵がいるエリアがありません", Toast.LENGTH_SHORT).show()
                            } else {
                                StyledChoiceDialog.Builder(this)
                                    .setTitle("ブレスを放つ対象エリア")
                                    .setItems(areas.map { a -> "${a.label} (敵${engine.activeEnemies().count { it.area == a }}体)" }.toTypedArray()) { _, aIdx ->
                                        val res = engine.executeCompanionSpecialAction(u, ca.key, targetArea = areas[aIdx])
                                        if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                                        else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                        refreshUi()
                                    }.show()
                            }
                        }
                        else -> {
                            val res = engine.executeCompanionSpecialAction(u, ca.key)
                            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                            else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                            refreshUi()
                        }
                    }
                })
            }
        }

        // 7.5 アーケインレリック準拠の種族特徴アクティブ能力（巨人化・獣変貌・黒炎・厳つき氷・竜の咆哮・胞子散布等）
        val racialActions = engine.availableRacialCombatActions(u, isPrep)
        for (ra in racialActions) {
            entries.add(ra.label to {
                if (ra.needsEnemyTarget) {
                    val candidates = if (ra.sameAreaEnemyOnly) {
                        engine.activeEnemies().filter { it.area == u.area }
                    } else {
                        engine.activeEnemies()
                    }
                    if (candidates.isEmpty()) {
                        Toast.makeText(this, "対象にできる敵がいません", Toast.LENGTH_SHORT).show()
                    } else {
                        StyledChoiceDialog.Builder(this)
                            .setTitle("${ra.label.substringAfter("] ").substringBefore("（")} の対象選択")
                            .setItems(candidates.map { "${it.name} (${engine.areaDisplayName(it.area)} / ${it.hpSummary()})" }.toTypedArray()) { _, eIdx ->
                                val res = engine.executeRacialCombatAction(u, ra.key, candidates[eIdx], isPrep)
                                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                                else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                refreshUi()
                            }
                            .show()
                    }
                } else {
                    val res = engine.executeRacialCombatAction(u, ra.key, null, isPrep)
                    if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (!isPrep && u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }
            })
        }

        // 7.5 アウトロープロファイルブック選択ルール「剣の恩寵」（1セッション1回＋RP再獲得最大2回：自身+4［失敗時温存］／他者支援+2）
        if (u.swordGraceEnabled && !u.swordGraceAvailable && u.swordGraceMidRecoveries < 2) {
            entries.add("🗣 [剣の恩寵] 信条・矜持ロールプレイで恩寵を再獲得（残${2 - u.swordGraceMidRecoveries}回/セッション）" to {
                val msg = engine.recoverSwordGraceByRoleplay(u)
                if (msg == "OK") {
                    if (u.sheetId.isNotBlank()) {
                        com.example.sw25floating.character.CharacterRepository.setSwordGraceAvailability(this, u.sheetId, true)
                    }
                } else {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
                refreshUi()
            })
        }
        if (u.swordGraceEnabled && u.swordGraceAvailable) {
            val preState = if (u.swordGraceSelfPreDeclared) "［現在セット中：タップで解除］" else "（次の自身の判定+4／失敗時は失わない）"
            entries.add("✨ [剣の恩寵] 名乗り事前宣言$preState" to {
                val res = engine.declareOwnSwordGrace(u)
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
                refreshUi()
            })
            val otherAllies = engine.allies().filter { it.id != u.id && it.companionType != "fellow" }
            if (otherAllies.isNotEmpty()) {
                entries.add("🤝 [剣の恩寵] 仲間を支援（味方1人の次の判定+2・重複不可・消費）" to {
                    StyledChoiceDialog.Builder(this)
                        .setTitle("${u.name} の「剣の恩寵(+2)」を託す味方")
                        .setItems(otherAllies.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, idx ->
                            val res = engine.grantAllySwordGrace(u, otherAllies[idx])
                            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                            refreshUi()
                        }.show()
                })
            }
        }

        // 8. 習得済みの防御系宣言特技・起き上がり
        if (u.hasCoverFeat) {
            entries.add("🛡 《かばう》宣言（同エリアの味方を庇う）" to {
                val others = engine.allies().filter { it.id != u.id }
                if (others.isEmpty()) {
                    Toast.makeText(this, "他にかばう対象の味方がいません", Toast.LENGTH_SHORT).show()
                } else {
                    StyledChoiceDialog.Builder(this)
                        .setTitle("${u.name} がかばう対象")
                        .setItems(others.map { it.name }.toTypedArray()) { _, tIdx ->
                            val res = engine.declareCover(u, others[tIdx])
                            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
                            refreshUi()
                        }.show()
                }
            })
        }
        if (!isPrep && u.hasFeat("ディフェンススタンス")) {
            entries.add("🛡 《ディフェンススタンス》（回避力+4 または 防護点+4）" to {
                StyledChoiceDialog.Builder(this)
                    .setTitle("《ディフェンススタンス》強化項目")
                    .setItems(arrayOf("回避力判定+4（その他判定-4）", "防護点+4（あらゆる判定-4）", "解除")) { _, idx ->
                        val mode = when (idx) { 0 -> "eva"; 1 -> "def"; else -> "" }
                        if (mode.isEmpty()) u.defenseStanceMode = "" else engine.declareDefenseStance(u, mode)
                        refreshUi()
                    }.show()
            })
        }
        if (!isPrep && u.isProne) {
            entries.add("🔄 [補助] 起き上がり（転倒解除・この手番の判定-2）" to {
                engine.standUp(u)
                refreshUi()
            })
        }

        // 8.7 『バトルマスタリー』全18流派の補助動作/△戦闘準備秘伝・専用主動作秘伝・闘技場ギミック
        for ((bmLabel, bmAction) in engine.availableBattleMasteryTacticalActions(u, isPrep)) {
            entries.add(bmLabel to {
                val res = bmAction.invoke()
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                else if (!isPrep && u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                refreshUi()
            })
        }

        // 8.8 『グリフォンロード ―黄金のキャラバン―』黄金呪刻・歪みの仮面・プラトーン戦術指示・バトルギミック発動
        if (!isPrep) {
            for ((gLabel, gAction) in engine.availableGriffonTacticalActions(u)) {
                entries.add(gLabel to {
                    val res = gAction.invoke()
                    if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    refreshUi()
                })
            }
        }

        // 9. 所持ポーション使用
        if (!isPrep && u.combatPotions.isNotEmpty()) {
            val modeTag = if (u.hasFeat("ポーションマスター")) "補助:ポーションマスター" else "主動作"
            for ((pName, qty) in u.combatPotions) {
                if (qty <= 0) continue
                entries.add("🧪 [$modeTag] 〈$pName〉×$qty を使用" to {
                    val sameAreaAllies = engine.allies().filter { it.area == u.area }
                    StyledChoiceDialog.Builder(this)
                        .setTitle("〈$pName〉を使用する対象")
                        .setItems(sameAreaAllies.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, idx ->
                            val res = engine.useCombatPotion(u, pName, sameAreaAllies[idx])
                            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                            else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                            refreshUi()
                        }.show()
                })
            }
        }

        if (entries.isEmpty()) {
            Toast.makeText(
                this,
                "${u.name} が現在使用できる習得済み練技・賦術・鼓咆・相域・宣言特技はありません",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        StyledChoiceDialog.Builder(this)
            .setTitle("${u.name} の習得技・補助・宣言（${entries.size}件）")
            .setItems(entries.map { it.first }.toTypedArray()) { _, which ->
                entries[which].second.invoke()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showAlchemyExecutionDialog(alchemist: CombatUnit, art: MasterArt, isPrep: Boolean) {
        val (color, amt) = try {
            val v = JSONObject(art.costJson).optJSONObject("value")
            (v?.optString("color", "赤")?.substringBefore("×")?.trim().orEmpty().ifEmpty { "赤" }) to (v?.optInt("amount", 1) ?: 1)
        } catch (_: Exception) {
            "赤" to 1
        }
        val availRanks = engine.availableCardRanksFor(alchemist, color, amt)
        if (availRanks.isEmpty()) {
            Toast.makeText(this, "必要な〈マテリアルカード($color×${amt}枚)〉を所持していません", Toast.LENGTH_LONG).show()
            return
        }

        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        val isHostile = art.resistance in setOf("短縮", "消滅")
        val candidates = if (isHostile && !isPrep) engine.activeEnemies() else engine.allies()
        if (candidates.isEmpty()) return

        val options = mutableListOf<Triple<String, String, Boolean>>() // label, rank, asAux
        for (r in availRanks) {
            options.add(Triple("${r}ランク / ▶▶補助動作（自動発動・達成値0）", r, true))
            if (!isPrep) {
                options.add(Triple("${r}ランク / ▶主動作（賦術判定を行う）", r, false))
            }
        }

        StyledChoiceDialog.Builder(this)
            .setTitle("賦術【$clean】のカードランクと動作（消費:${color}×$amt）")
            .setItems(options.map { it.first }.toTypedArray()) { _, oIdx ->
                val (_, rank, asAux) = options[oIdx]
                StyledChoiceDialog.Builder(this)
                    .setTitle("【$clean($rank)】の対象")
                    .setItems(candidates.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, cIdx ->
                        val res = engine.performAlchemyArt(alchemist, art, rank, asAux, candidates[cIdx], isPrep)
                        if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                        else if (!isPrep && alchemist.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                        refreshUi()
                    }.show()
            }.show()
    }

    private fun showGeomancyPointsDialog(geo: CombatUnit, art: MasterArt) {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        val aspect = when {
            clean.startsWith("天相") -> "天"
            clean.startsWith("地相") -> "地"
            else -> "人"
        }
        val curPts = when (aspect) { "天" -> geo.myakuTen; "地" -> geo.myakuChi; else -> geo.myakuJin }
        if (curPts <= 0) {
            Toast.makeText(this, "${aspect}の命脈点が0点のため使用できません", Toast.LENGTH_SHORT).show()
            return
        }
        val maxSpend = minOf(4, curPts)
        val labels = (1..maxSpend).map { "${aspect}の命脈点を $it 点消費して発動" }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("相域【$clean】（現在 ${aspect}:$curPts 点）")
            .setItems(labels) { _, idx ->
                val res = engine.activateGeomancy(geo, art, idx + 1)
                if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                refreshUi()
            }.show()
    }

    // =========================================================================
    // 戦況・能力詳細ダイアログ（味方の厳密習得データ・持続効果・敵の知能＆特殊能力確認）
    // =========================================================================
    private fun showBattleInspectDialog() {
        val sb = StringBuilder()
        sb.append("=== 味方PC一覧 ===\n")
        for (a in engine.allies()) {
            sb.append("■ ${a.name} (Lv.${a.level} ${a.race}) [${a.area.label}]\n")
            sb.append("  ${a.hpSummary()} / 防護:${a.primaryPart().defPoint + a.totalDefMod()} 回避:${a.primaryPart().evaBase + a.totalEvaMod(true)}\n")
            if (a.learnedFeats.isNotEmpty()) sb.append("  特技: ${a.learnedFeats.joinToString(" ")}\n")
            if (a.learnedEnhancerArts.isNotEmpty()) sb.append("  練技(${a.learnedEnhancerArts.size}): ${a.learnedEnhancerArts.joinToString("、") { it.name }}\n")
            if (a.learnedSongs.isNotEmpty()) sb.append("  呪歌/終律(${a.learnedSongs.size}): ${a.learnedSongs.joinToString("、") { it.name }} [楽素 ↑${a.upbeat}/↓${a.calm}/♡${a.charm}]\n")
            if (a.learnedAlchemyArts.isNotEmpty()) sb.append("  賦術(${a.learnedAlchemyArts.size}): ${a.learnedAlchemyArts.joinToString("、") { it.name }}\n")
            if (a.learnedGeomancyArts.isNotEmpty()) sb.append("  相域(${a.learnedGeomancyArts.size}): ${a.learnedGeomancyArts.joinToString("、") { it.name }}\n")
            if (a.learnedWarleaderArts.isNotEmpty()) sb.append("  鼓咆/陣率(${a.learnedWarleaderArts.size}): ${a.learnedWarleaderArts.joinToString("、") { it.name }} [陣気:${a.jinki}]\n")
            if (a.learnedRidingArts.isNotEmpty()) sb.append("  騎芸(${a.learnedRidingArts.size}): ${a.learnedRidingArts.joinToString("、") { it.name }}\n")
            if (a.effects.isNotEmpty()) sb.append("  持続効果: ${a.effects.joinToString(", ") { "${it.label}(残${it.remainingRounds}R)" }}\n")
            sb.append("\n")
        }

        sb.append("=== 敵魔物一覧 ===\n")
        for (e in engine.enemies()) {
            val state = if (e.isDefeated()) "【撃破】" else "[${e.area.label}]"
            if (!e.knowledgeKnown && engine.phase != CombatPhase.SETUP && engine.phase != CombatPhase.FINISHED) {
                sb.append("■ ${e.name} $state (正体不明：知名度${e.notoriety}未達成)\n  ${e.hpSummary()}\n\n")
            } else {
                sb.append("■ ${e.name} (Lv.${e.level} ${e.category} / 知能:${e.intelligence}) $state\n")
                sb.append("  ${e.hpSummary()} / 生命抵抗:${e.vitResFixed} 精神抵抗:${e.mndResFixed}\n")
                if (e.weaknessRevealed || engine.phase == CombatPhase.SETUP) {
                    sb.append("  弱点: ${e.weaknessText.ifBlank { "なし" }}${if (e.weaknessDoubled) " (弱点看破×2倍)" else ""}\n")
                }
                for (ab in e.rawAbilities.take(8)) {
                    sb.append("  ・[${ab.actionType}/${ab.partScope}] ${ab.name}: ${ab.description.take(56)}\n")
                }
                if (e.effects.isNotEmpty()) sb.append("  持続効果: ${e.effects.joinToString(", ") { "${it.label}(残${it.remainingRounds}R)" }}\n")
                sb.append("\n")
            }
        }

        val sv = ScrollView(this)
        val tv = TextView(this).apply {
            text = sb.toString().trimEnd()
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(this@CombatActivity, R.color.text_primary))
            setPadding(40, 24, 40, 24)
        }
        sv.addView(tv)

        AlertDialog.Builder(this)
            .setTitle("戦況・習得能力・敵知能データ詳細")
            .setView(sv)
            .setPositiveButton("閉じる", null)
            .show()
    }

    private fun initAutoRaxiaBattlefieldTheme() {
        val regId = activeWorldPayload?.regionId?.takeIf { it.isNotBlank() }
            ?: RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val curRegion = db.loadWorldRegions().firstOrNull { it.id == regId }
        val resolved = HexTerrainMap.resolveThemeForContext(curRegion, activeWorldPayload, activeScenarioJson)
        engine.applyBattlefieldTheme(resolved, redeployIfSetup = false)
    }

    private fun showBattlefieldTerrainThemeDialog() {
        val themes = HexBattlefieldTheme.entries
        StyledChoiceDialog.show(
            context = this,
            title = "🏞 戦闘場所・ラクシア地形ヘクスマップ選択",
            subtitle = "ワールドマップの滞在地域やシナリオ場所から自動選択されますが、任意の地形タイルへ切り替えることもできます。",
            options = themes.map { t ->
                val mark = if (t == engine.battlefieldTheme) "★現在 " else ""
                "$mark${t.title}\n${t.subtitle}"
            }
        ) { idx ->
            val picked = themes[idx]
            pendingMovePreviewHex = null
            srpgBoardView.overlayPreview = null
            engine.applyBattlefieldTheme(picked, redeployIfSetup = true)
            srpgBoardView.fitAllUnits()
            engine.log("🏞 戦場マップを【${picked.title}】に変更しました。")
            refreshUi()
        }
    }

    private fun renderSrpgQuickBar() {
        panelSrpgQuickBar.removeAllViews()
        if (!engine.isExpertCombatMode) {
            hsvSrpgQuickBar.visibility = View.GONE
            return
        }

        val isDeployLike = engine.phase in setOf(
            CombatPhase.SETUP,
            CombatPhase.PREP,
            CombatPhase.CHECK_KNOWLEDGE_INIT,
            CombatPhase.DEPLOY_FIRST,
            CombatPhase.DEPLOY_SECOND
        )
        if (isDeployLike) {
            hsvSrpgQuickBar.visibility = View.VISIBLE
            val formations = listOf(
                0 to "標準二列陣",
                1 to "前衛密集陣",
                2 to "広域散開陣",
                3 to "後衛護衛陣"
            )
            formations.forEach { (styleId, label) ->
                val active = engine.deployFormationStyle == styleId
                panelSrpgQuickBar.addView(makeQuickBarChip(
                    text = (if (active) "★" else "📍") + label,
                    bgHex = if (active) "#0284C7" else "#1E293B",
                    borderHex = if (active) "#7DD3FC" else "#475569"
                ) {
                    engine.deployFormationStyle = styleId
                    ExpertCombatRules.deployInitial2dFormation(
                        engine.units,
                        engine.expertEncounterDistanceM,
                        engine.terrainMap,
                        styleId
                    )
                    srpgBoardView.fitAllUnits()
                    tvSrpgTapHint.text = "📍 初期陣形を【$label】に変更しました（味方駒→青枠ヘクスをタップして個別微調整も可能）"
                    refreshUi()
                })
            }
            return
        }

        // 手番味方の移動プレビュー中ならワンタップ確定ボタン群を表示！
        val previewHex = pendingMovePreviewHex
        val active = engine.activeUnit()
        if (previewHex != null && active != null && active.isAlly && active.movedThisTurn == MoveType.NONE &&
            engine.phase in setOf(CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND)
        ) {
            val path = engine.terrainMap.findShortestPassablePath(
                active.hexQ, active.hexR, previewHex.q, previewHex.r,
                active.flightBonus > 0, active.moveSpeedMeters * 3 + 6
            )
            if (path != null) {
                val steps = (path.size - 1).coerceAtLeast(0)
                val limCap = min(3, active.moveSpeedMeters)
                val normCap = active.moveSpeedMeters
                val fullCap = active.moveSpeedMeters * 3
                val options = mutableListOf<Triple<String, String, MoveType>>()
                if (steps <= limCap) {
                    options.add(Triple("👣 制限移動で確定(${steps}m)", "#0891B2", MoveType.LIMITED))
                }
                if (steps <= normCap) {
                    options.add(Triple("🏃 通常移動で確定(${steps}m)", "#059669", MoveType.NORMAL))
                }
                if (steps in (normCap + 1)..fullCap) {
                    options.add(Triple("⚡ 全力移動で確定(${steps}m/主動作終了)", "#D97706", MoveType.FULL))
                }
                if (options.isNotEmpty()) {
                    hsvSrpgQuickBar.visibility = View.VISIBLE
                    for ((lbl, bg, mvType) in options) {
                        panelSrpgQuickBar.addView(makeQuickBarChip(lbl, bg, "#A7F3D0") {
                            executeConfirmedTapMove(active, mvType, previewHex)
                        })
                    }
                    panelSrpgQuickBar.addView(makeQuickBarChip("× 解除", "#334155", "#94A3B8") {
                        pendingMovePreviewHex = null
                        srpgBoardView.overlayPreview = null
                        tvSrpgTapHint.text = "移動プレビューを解除しました。"
                        refreshUi()
                    })
                    return
                }
            }
        }

        hsvSrpgQuickBar.visibility = View.GONE
    }

    private fun makeQuickBarChip(
        text: String,
        bgHex: String,
        borderHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 10.4f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = dp(7).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(1), Color.parseColor(borderHex))
            }
            setPadding(dp(9), dp(5), dp(9), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(5) }
            setOnClickListener { onClick() }
        }
    }

    private fun executeConfirmedTapMove(u: CombatUnit, moveType: MoveType, dest: HexCoord) {
        val prevQ = u.displayHexQ
        val prevR = u.displayHexR
        val res = engine.moveUnit2d(u, moveType, dest.q.toDouble(), dest.r.toDouble())
        pendingMovePreviewHex = null
        srpgBoardView.overlayPreview = null
        if (res != "OK") {
            Toast.makeText(this, res, Toast.LENGTH_LONG).show()
        } else {
            tvSrpgTapHint.text = "✅ ${u.name}: Hex($prevQ,$prevR) ➔ Hex(${u.displayHexQ},${u.displayHexR}) へ【${u.actualMovedMetersThisTurn}m (${u.movedThisTurn.label})】移動！"
            if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
        }
        refreshUi()
    }

    private fun refreshUi() {
        val expert = engine.isExpertCombatMode
        tvCombatModeTitle.text = if (expert) "SW2.5 熟練戦闘 [⬢${engine.battlefieldTheme.shortName} / 1マス=1m]" else "SW2.5 基本戦闘（MA準拠）"
        btnToggleCombatRule.text = if (expert) "📋 基本へ" else "⬢ 熟練ヘクスへ"
        btnSrpgTerrain.visibility = if (expert) View.VISIBLE else View.GONE
        btnSrpgTerrain.text = "🏞 地形:${engine.battlefieldTheme.shortName}"
        btnExpertDistance.visibility = if (expert) View.VISIBLE else View.GONE
        btnExpertDistance.text = "📏 遭遇:${engine.expertEncounterDistanceM}m"
        btnSrpgFit.visibility = if (expert) View.VISIBLE else View.GONE
        btnExpertAmbush.visibility = if (expert) View.VISIBLE else View.GONE

        svBasicField.visibility = if (expert) View.GONE else View.VISIBLE
        frameSrpgBoard.visibility = if (expert) View.VISIBLE else View.GONE
        hsvUnitStatusStrip.visibility = if (expert) View.VISIBLE else View.GONE

        if (expert) {
            srpgBoardView.invalidate()
            renderSrpgQuickBar()
            CombatResolutionUiHelper.renderUnitStatusStripInto(
                context = this,
                container = containerUnitStatusCards,
                engine = engine,
                selectedUnitId = srpgBoardView.selectedUnitId
            ) { tappedUnit ->
                srpgBoardView.focusOnUnit(tappedUnit)
                handleSrpgUnitTokenTapped(tappedUnit)
                refreshUi()
            }
        } else {
            CombatResolutionUiHelper.renderModernBasicBattlefieldInto(
                context = this,
                container = containerBasicVisualZones,
                engine = engine,
                selectedUnitId = srpgBoardView.selectedUnitId
            ) { tappedUnit ->
                srpgBoardView.selectedUnitId = tappedUnit.id
                val core = tappedUnit.primaryPart()
                val effDef = (core.defPoint + tappedUnit.totalDefMod()).coerceAtLeast(0)
                Toast.makeText(
                    this,
                    "${tappedUnit.name} (Lv.${tappedUnit.level}) HP:${core.currentHp}/${core.maxHp} MP:${core.currentMp}/${core.maxMp} 防護:$effDef",
                    Toast.LENGTH_SHORT
                ).show()
                refreshUi()
            }
        }

        tvBattlefield.text = engine.formatBattlefieldText()

        // ダイス目・発動効果・結果の現代的アクション解決カードを更新（新しいログが増えたら最新カードへ自動フォーカス）
        val actionCards = CombatResolutionUiHelper.parseActionCardsFromLogs(engine.logs, engine.units)
        if (engine.logs.size != lastParsedLogSize) {
            lastParsedLogSize = engine.logs.size
            selectedActionCardIndex = (actionCards.size - 1).coerceAtLeast(0)
        } else if (actionCards.isNotEmpty()) {
            selectedActionCardIndex = selectedActionCardIndex.coerceIn(0, actionCards.lastIndex)
        }
        CombatResolutionUiHelper.renderResolutionBannerInto(
            context = this,
            container = containerResolutionCard,
            cards = actionCards,
            currentIndex = selectedActionCardIndex.coerceAtLeast(0),
            isRawLogExpanded = isRawLogExpanded,
            totalRawLogLines = engine.logs.size,
            onSelectCardIndex = { newIdx ->
                selectedActionCardIndex = newIdx
                refreshUi()
            },
            onToggleRawLog = {
                isRawLogExpanded = !isRawLogExpanded
                svCombatLog.visibility = if (isRawLogExpanded) View.VISIBLE else View.GONE
                if (isRawLogExpanded) {
                    svCombatLog.post { svCombatLog.fullScroll(View.FOCUS_DOWN) }
                }
                refreshUi()
            }
        )

        svCombatLog.visibility = if (isRawLogExpanded) View.VISIBLE else View.GONE
        tvCombatLog.text = engine.logs.joinToString("\n")
        if (isRawLogExpanded) {
            svCombatLog.post { svCombatLog.fullScroll(View.FOCUS_DOWN) }
        }
        btnToggleFixed.text = if (engine.useMonsterFixedValue) "敵:固定値" else "敵:2d6"

        panelSetup.visibility = View.GONE
        panelPrep.visibility = View.GONE
        panelDeploy.visibility = View.GONE
        panelSecondPrep.visibility = View.GONE
        panelAllyCommand.visibility = View.GONE
        panelEnemyCommand.visibility = View.GONE
        panelFinished.visibility = View.GONE

        when (engine.phase) {
            CombatPhase.SETUP -> {
                panelSetup.visibility = View.VISIBLE
                tvTurnPrompt.text = "編成中：味方${engine.allies().size}名 / 敵${engine.enemies().size}体"
            }
            CombatPhase.PREP -> {
                panelPrep.visibility = View.VISIBLE
                tvTurnPrompt.text = "戦闘準備：△練技・△魔法・△賦術・かばう後、判定へ進んでください"
            }
            CombatPhase.CHECK_KNOWLEDGE_INIT, CombatPhase.DEPLOY_FIRST, CombatPhase.DEPLOY_SECOND -> {
                panelDeploy.visibility = View.VISIBLE
                findViewById<Button>(R.id.btn_toggle_deploy).text = if (expert) "📍 初期2D座標調整" else "前線／後方 切替"
                tvTurnPrompt.text = if (expert) {
                    "初期2D配置（遭遇距離${engine.expertEncounterDistanceM}m）：盤面タップで味方座標を調整できます"
                } else if (engine.allyFirst) {
                    "初期配置（PC先攻）：自由に前線／後方を決定"
                } else {
                    "初期配置（PC後攻）：規定数以上を前線に配置"
                }
            }
            CombatPhase.SECOND_PREP -> {
                panelSecondPrep.visibility = View.VISIBLE
                tvTurnPrompt.text = "【1.6 第二戦闘準備(ET p.70)】敵の2D配置を見て追加の△準備・かばうを実行できます"
            }
            CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND -> {
                val isAllyTurn = (engine.phase == CombatPhase.TURN_FIRST && engine.allyFirst) ||
                    (engine.phase == CombatPhase.TURN_SECOND && !engine.allyFirst)
                if (isAllyTurn) {
                    panelAllyCommand.visibility = View.VISIBLE
                    val u = engine.activeUnit()
                    if (u != null && u.isActionLocked()) {
                        tvTurnPrompt.text = "⛔ ${u.name} は行動不能状態です（「たいき」で次へ）"
                    } else {
                        val wStr = u?.currentWeapon()?.name ?: ""
                        val mvDetail = if (u != null && expert) {
                            if (u.movedThisTurn == MoveType.NONE) "未移動(上限:${u.moveSpeedMeters}m)"
                            else "${u.movedThisTurn.label}(${u.actualMovedMetersThisTurn}m移動済)"
                        } else u?.movedThisTurn?.label ?: ""
                        tvTurnPrompt.text = if (u != null) "▶ ${u.name} [$wStr / 移動:$mvDetail]" else "行動する味方を選択"
                    }
                } else {
                    panelEnemyCommand.visibility = View.VISIBLE
                    tvTurnPrompt.text = "▶ 敵陣営のターン（知能・特殊能力に応じて行動）"
                }
            }
            CombatPhase.FINISHED -> {
                panelFinished.visibility = View.VISIBLE
                val payload = activeWorldPayload
                if (!worldVictoryRecorded && payload != null && engine.enemies().isNotEmpty() && engine.enemies().all { it.isDefeated() }) {
                    worldVictoryRecorded = true
                    RaxiaWorldRepository.recordPendingCombatVictory(this, payload)
                }
                deliverScenarioBattleResultIfNeeded()
                tvTurnPrompt.text = if (activeScenarioJson != null) {
                    "戦闘終了：「🎭 シナリオ画面へ戻る」でシナリオが進行します"
                } else {
                    "戦闘終了：ログの戦利品を確認してください"
                }
            }
        }
    }

    private fun applyScenarioBattleModifiersIfNeeded() {
        val sc = activeScenarioJson ?: return
        val pcStatuses = sc.optJSONObject("pcStatuses")
        if (pcStatuses != null) {
            for (u in engine.allies()) {
                if (u.sheetId.isBlank()) continue
                val st = pcStatuses.optJSONObject(u.sheetId) ?: continue
                val part = u.parts.firstOrNull()
                if (part != null) {
                    part.currentHp = st.optInt("currentHp", part.currentHp).coerceIn(1, part.maxHp)
                    part.currentMp = st.optInt("currentMp", part.currentMp).coerceIn(0, part.maxMp)
                }
                if (st.optBoolean("guideWeaponBuff", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "guide_wpn",
                            label = "⚔魔剣の祝福(魔法武器+1/+1)",
                            casterId = "guide",
                            remainingRounds = 999,
                            isMagic = true,
                            hitMod = 1,
                            physDmgMod = 1,
                            weaponMagical = true
                        )
                    )
                    engine.log("  ✨ ${u.name}: 迷宮の案内人の加護［魔法の武器化・命中+1・物理D+1］適用！")
                }
                if (st.optBoolean("guideArmorBuff", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "guide_arm",
                            label = "🛡魔剣の守護(被D-1)",
                            casterId = "guide",
                            remainingRounds = 999,
                            isMagic = true,
                            physReduce = 1,
                            magicReduce = 1
                        )
                    )
                }
                if (st.optBoolean("guideResistBuff", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "guide_res",
                            label = "✨魔剣の抵抗(+1)",
                            casterId = "guide",
                            remainingRounds = 999,
                            isMagic = true,
                            vitResMod = 1,
                            mndResMod = 1
                        )
                    )
                }
                if (st.optBoolean("hasRotLungDisease", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "rot_lung",
                            label = "🍄腐肺病(行使-2)",
                            casterId = "trap",
                            remainingRounds = 999,
                            isHarmful = true,
                            magicCastMod = -2
                        )
                    )
                }
                if (st.optBoolean("hasPoisonDebuff", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "box_poison",
                            label = "☠毒ガス(命回-1)",
                            casterId = "trap",
                            remainingRounds = 999,
                            isHarmful = true,
                            hitMod = -1,
                            evaMod = -1
                        )
                    )
                }
                if (st.optBoolean("hasWraithCurse", false)) {
                    u.effects.add(
                        TimedEffect(
                            sourceKey = "wraith_curse",
                            label = "👻死人の呪い(判定-1)",
                            casterId = "trap",
                            remainingRounds = 999,
                            isHarmful = true,
                            hitMod = -1,
                            evaMod = -1,
                            magicCastMod = -1,
                            vitResMod = -1,
                            mndResMod = -1
                        )
                    )
                }
            }
        }

        if (sc.optBoolean("phantomWeaknessKnown", false)) {
            engine.enemies().filter { it.name.contains("ファントム") }.forEach {
                it.knowledgeKnown = true
                it.weaknessRevealed = true
            }
            engine.log("  💡 拝廊で聞き取った亡霊の助言により、ファントムの弱点（炎属性ダメージ+3・魔法武器有効）を最初から把握しています！")
        }

        if (sc.optBoolean("useAgedMeatLure", false)) {
            for (e in engine.enemies().filter { it.name.contains("ディノス") }) {
                val d1 = kotlin.random.Random.nextInt(1, 7)
                val d2 = kotlin.random.Random.nextInt(1, 7)
                val total = 5 + d1 + d2
                if (total < 14) {
                    e.effects.add(
                        TimedEffect(
                            sourceKey = "aged_meat_lure",
                            label = "🍖熟成肉に夢中(1R行動不能)",
                            casterId = "item",
                            remainingRounds = 1,
                            isHarmful = true,
                            actionLocked = true
                        )
                    )
                    engine.log("  🍖 ${e.name}: 〈熟成肉の塊〉の匂いに精神抵抗失敗（5+[$d1,$d2]=$total vs 14）→ 第1ラウンドは肉に夢中で行動不能！")
                } else {
                    engine.log("  🍖 ${e.name}: 〈熟成肉の塊〉の誘惑に精神抵抗成功（5+[$d1,$d2]=$total vs 14）")
                }
            }
        }

        if (sc.optBoolean("nonLethalMagiBattle", false)) {
            engine.nonLethalMagiBattle = true
            engine.log("  🏅 【『七色のマナ』公式“魔技戦”結界】事前魔法禁止・HP0以下になっても死亡しない非殺傷決闘保護が有効です（ユーシズ p.84）！")
        }
        val subdueHp = sc.optInt("subdueBossAtHpLe", 0)
        if (subdueHp > 0) {
            engine.subdueBossAtHpLe = subdueHp
        }
        val grTag = sc.optString("griffonGimmickTag", "")
        if (grTag.isNotEmpty()) {
            engine.griffonGimmickTag = grTag
            if (grTag == "ep9_curtain_mirror" && subdueHp > 0) {
                engine.griffonHandMercyActive = true
            }
        }
        val bmReg = sc.optString("bmArenaRegulation", "")
        if (bmReg.isNotEmpty()) {
            engine.bmArenaRegulation = bmReg
            engine.bmArenaPuddleDrained = false
            engine.bmArenaHypePoints = 0
        }
        val bmAi = sc.optInt("bmArenaAiRoll", 0)
        if (bmAi in 1..6) {
            engine.bmArenaAiRoll = bmAi
        }
        val openThunder = sc.optInt("openingThunderPts", 0)
        if (openThunder > 0 && engine.allies().isNotEmpty()) {
            val victim = engine.allies().random()
            val vp = victim.parts.firstOrNull()
            if (vp != null) {
                val dmg = openThunder * 2
                vp.currentHp = (vp.currentHp - dmg).coerceAtLeast(1)
                engine.log("  ⚡☯ 【魔神像ギミック：天相・降雷(${openThunder}点)】戦闘開幕と同時に雷撃が落ち、${victim.name} に確定ダメージ【$dmg 点】！（ユーシズ p.71）")
            }
        }
        if (sc.optBoolean("enemyPreBuffed", false)) {
            if (engine.griffonGimmickTag == "ep5_indoors") {
                for (e in engine.enemies().filter { it.name.contains("ヴァンパイアハウンド") }) {
                    e.abilityUsesCount["vamp_frenzy"] = 2
                    e.effects.add(TimedEffect("gr:vamp_frenzy", "🩸吸血狂い×2(命+2/打+2/回-2)", e.id, 99, hitMod = 2, physDmgMod = 2, evaMod = -2))
                }
                engine.log("  🩸 【第5話移動速度2以下差分】到着が遅れたため、ヴァンパイアハウンドが既に血を啜り『○吸血狂い×2段階』強化状態となっています！（グリフォンロード p.62）")
            } else {
                for (e in engine.enemies()) {
                    e.effects.add(
                        TimedEffect(
                            sourceKey = "ysz_jin_prebuff",
                            label = "🔮事前強化(防護+2/打撃+2)",
                            casterId = "jin",
                            remainingRounds = 18,
                            defMod = 2,
                            physDmgMod = 2
                        )
                    )
                }
                engine.log("  ⚠ 扉の破壊音に気づいたジンたちが事前に【プロテクション】【エンチャント・ウェポン】等で戦闘態勢を整えています！（ユーシズ p.86）")
            }
        }

        if (sc.optBoolean("enemyAmbush", false)) {
            engine.log("  ⚠ 奇襲警戒：敵側の不意打ち態勢です！")
        } else if (sc.optBoolean("partyAmbushBonus", false)) {
            for (u in engine.allies()) {
                u.effects.add(
                    TimedEffect(
                        sourceKey = "party_ambush",
                        label = "🎯隠密奇襲(1R命中+2)",
                        casterId = "party",
                        remainingRounds = 1,
                        hitMod = 2
                    )
                )
            }
            engine.log("  🎯 隠密奇襲成功：第1ラウンド、味方全員の命中力に+2ボーナス！")
        }
    }

    private fun deliverScenarioBattleResultIfNeeded() {
        val sc = activeScenarioJson ?: return
        val victory = engine.enemies().isNotEmpty() && engine.enemies().all { it.isDefeated() }
        val defeatedLvSum = engine.enemies().filter { it.isDefeated() }.sumOf { it.level }
        val hpObj = JSONObject()
        val mpObj = JSONObject()
        for (u in engine.allies()) {
            if (u.sheetId.isNotBlank()) {
                val p = u.parts.firstOrNull()
                if (p != null) {
                    hpObj.put(u.sheetId, p.currentHp.coerceAtLeast(1))
                    mpObj.put(u.sheetId, p.currentMp.coerceAtLeast(0))
                }
            }
        }
        val resJson = JSONObject().apply {
            put("battleId", sc.optString("battleId", ""))
            put("victory", victory)
            put("defeatedLvSum", defeatedLvSum)
            put("allyHp", hpObj)
            put("allyMp", mpObj)
            engine.bossCapturedAlive?.let { put("bossCapturedAlive", it) }
        }.toString()
        setResult(RESULT_OK, android.content.Intent().putExtra(EXTRA_SCENARIO_RESULT_JSON, resJson))
    }

    private fun fallbackMonsters(): List<MasterMonster> = listOf(
        MasterMonster(
            id = "fb_goblin", category = "蛮族", level = 2, name = "ゴブリン",
            initiative = 11, notoriety = 5, weaknessVal = 10, weakness = "魔法ダメージ+2点",
            vitResBase = 3, mndResBase = 3, corePart = "本体", extJson = "{}",
            parts = listOf(MasterMonsterPart("本体", 1, "武器", 3, 10, "2d+2", 3, 10, 2, 16, 12, true)),
            spoils = listOf(MasterMonsterSpoil("2-3", "粗末な武器(10G)"), MasterMonsterSpoil("4-9", "武器(30G)"), MasterMonsterSpoil("10-", "意匠を凝らした武器(150G)")),
            intelligence = "低い"
        )
    )

    private fun showAddFellowToBattleDialog() {
        val savedFellows = FellowRepository.loadAll(this)
        val starters = FellowGenerator.STARTER_FELLOWS
        val merged = mutableListOf<Pair<String, FellowProfile>>()
        savedFellows.forEach { f ->
            val tag = if (f.inParty) "[同行登録]" else "[待機登録]"
            merged.add("$tag ${f.name} (Lv.${f.level} ${f.race} / ${f.skillsSummary})" to f)
        }
        starters.forEach { f ->
            merged.add("[サンプルフェロー] ${f.name} (Lv.${f.level} ${f.race} / ${f.skillsSummary})" to f)
        }
        StyledChoiceDialog.Builder(this)
            .setTitle("戦闘に参加させるフェローを選択")
            .setItems(merged.map { it.first }.toTypedArray()) { _, idx ->
                val added = engine.addFellowUnit(merged[idx].second)
                engine.log("フェロー参加: ${added.name}（1d6行動表NPC・被弾なし）")
                refreshUi()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showFellow1d6TurnDialog(fellowUnit: CombatUnit) {
        val rolled = engine.rollFellowRow(fellowUnit) ?: return
        val (d6, row) = rolled
        // 基本の第一行動欄 ＋ エピックトレジャリー p.82「フェロー拡張行動表：第二行動欄（想定出目 6/5/4/3）」を両方提示！
        val secAssumed = EpicTreasuryCatalog.secondColumnAssumedRoll(row.assumedRoll)
        val secondColOpts = row.options.map { baseOpt ->
            EpicTreasuryCatalog.buildSecondColumnOption(row.assumedRoll, baseOpt)
        }
        val opts = row.options + secondColOpts
        val labels = opts.mapIndexed { idx, opt ->
            val isSecond = idx >= row.options.size
            val colTag = if (isSecond) "［ET拡張:第二行動欄(想定出目$secAssumed)］" else "［第一行動欄(想定出目${row.assumedRoll})］"
            val line = if (opt.dialogue.isNotBlank()) "\n  ${opt.dialogue}" else ""
            "$colTag 【${opt.title}】\n  効果: ${opt.summaryText()}（消費:${opt.costNote}）$line"
        }.toTypedArray()

        StyledChoiceDialog.Builder(this)
            .setTitle("🎲 ${fellowUnit.name} の1d6行動ロール → 出目【$d6】（${row.rollRange}欄）")
            .setItems(labels) { _, idx ->
                val chosen = opts[idx]
                when (chosen.actionKind) {
                    "phys_melee", "phys_ranged", "mag_attack_single", "debuff_enemy" -> {
                        val foes = if (chosen.actionKind == "phys_melee") {
                            engine.activeEnemies().filter { it.area == fellowUnit.area }.ifEmpty { engine.activeEnemies() }
                        } else {
                            engine.activeEnemies()
                        }
                        if (foes.size <= 1) {
                            engine.executeFellowAction(fellowUnit, d6, row, chosen, foes.firstOrNull())
                            if (fellowUnit.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                            refreshUi()
                        } else {
                            StyledChoiceDialog.Builder(this)
                                .setTitle("【${chosen.title}】の対象敵を選択")
                                .setItems(foes.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, fIdx ->
                                    engine.executeFellowAction(fellowUnit, d6, row, chosen, foes[fIdx])
                                    if (fellowUnit.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                    refreshUi()
                                }.show()
                        }
                    }
                    "heal_single", "cover_ally" -> {
                        val allies = engine.activeAllies()
                        if (allies.size <= 1) {
                            engine.executeFellowAction(fellowUnit, d6, row, chosen, allies.firstOrNull())
                            if (fellowUnit.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                            refreshUi()
                        } else {
                            StyledChoiceDialog.Builder(this)
                                .setTitle("【${chosen.title}】の対象味方を選択")
                                .setItems(allies.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, aIdx ->
                                    engine.executeFellowAction(fellowUnit, d6, row, chosen, allies[aIdx])
                                    if (fellowUnit.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                                    refreshUi()
                                }.show()
                        }
                    }
                    else -> {
                        engine.executeFellowAction(fellowUnit, d6, row, chosen, null)
                        if (fellowUnit.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                        refreshUi()
                    }
                }
            }
            .setNeutralButton("待機して手番終了") { _, _ ->
                engine.log("  ${fellowUnit.name}: 出目[$d6] 待機を選択")
                engine.finishCurrentUnitTurn()
                refreshUi()
            }
            .show()
    }


    // =========================================================================
    // エピックトレジャリー：熟練戦闘 (2D SRPG盤面) ＆ トレジャードロップ専用ダイアログ群
    // =========================================================================
    private fun showExpertEncounterDistanceDialog() {
        val presets = ExpertEncounterPreset.entries
        StyledChoiceDialog.show(
            context = this,
            title = "📏 熟練戦闘の初期遭遇距離を選択（ET p.70）",
            subtitle = "指揮官同士をこの距離に配置し、どの敵味方ペアもこれより近くならないよう2D展開します。",
            options = presets.map { "${it.label}\n${it.summary}" }
        ) { idx ->
            engine.expertEncounterDistanceM = presets[idx].distanceMeters
            engine.terrainMap = HexTerrainMap.generate(engine.battlefieldTheme, engine.expertEncounterDistanceM)
            if (engine.phase in setOf(CombatPhase.SETUP, CombatPhase.PREP, CombatPhase.DEPLOY_FIRST, CombatPhase.DEPLOY_SECOND)) {
                ExpertCombatRules.deployInitial2dFormation(
                    engine.units,
                    engine.expertEncounterDistanceM,
                    engine.terrainMap,
                    engine.deployFormationStyle
                )
                srpgBoardView.fitAllUnits()
            }
            engine.log("📏 初期遭遇距離を ${engine.expertEncounterDistanceM}m（${presets[idx].label}）に設定しました。")
            refreshUi()
        }
    }

    private fun showExpertPcAmbushDialog() {
        val modes = listOf(
            "制限移動またはその場で待機して奇襲（隠密判定 +2）" to 2,
            "通常移動しながら接近して奇襲（隠密判定 ±0）" to 0,
            "全力移動で強襲を試みる（隠密判定 -4）" to -4
        )
        StyledChoiceDialog.show(
            context = this,
            title = "🥷 PCによる不意打ち（ET p.80 選択ルール）",
            subtitle = "味方全員の隠密判定 vs 敵全員の危険感知判定（現在距離${engine.expertEncounterDistanceM}m）。全員成功で1R敵は行動・回避不能！",
            options = modes.map { it.first }
        ) { idx ->
            engine.runExpertPcAmbush(modes[idx].second)
            srpgBoardView.fitAllUnits()
            refreshUi()
        }
    }

    private fun handleSrpgGridCoordinateTapped(gx: Double, gy: Double) {
        if (!engine.isExpertCombatMode) return
        when (engine.phase) {
            CombatPhase.SETUP, CombatPhase.PREP, CombatPhase.DEPLOY_FIRST, CombatPhase.DEPLOY_SECOND -> {
                val targetAlly = engine.units.firstOrNull { it.id == srpgBoardView.selectedUnitId && it.isAlly && it.companionType != "fellow" }
                    ?: engine.combatantAllies().firstOrNull()
                    ?: return
                val err = engine.setAllyInitial2dPosition(targetAlly, gx, gy)
                if (err != null) {
                    Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
                } else {
                    tvSrpgTapHint.text = "📍 ${targetAlly.name} を (${ExpertCombatRules.fmtCoord(gx)}, ${ExpertCombatRules.fmtCoord(gy)}) に初期配置しました"
                }
                refreshUi()
            }
            CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND -> {
                val u = engine.activeUnit() ?: return
                if (!u.isAlly || u.companionType == "fellow") return
                if (u.movedThisTurn != MoveType.NONE) {
                    tvSrpgTapHint.text = "ℹ ${u.name} は移動済み（${u.actualMovedMetersThisTurn}m・${u.movedThisTurn.label}）。敵駒をタップして攻撃・魔法を行えます。"
                    return
                }
                val hq = gx.toInt()
                val hr = gy.toInt()
                val tappedCoord = HexCoord(hq, hr)
                val canFly = u.flightBonus > 0
                val tile = engine.terrainMap.tileAt(hq, hr)

                if (!tile.isPassable(canFly)) {
                    pendingMovePreviewHex = null
                    srpgBoardView.overlayPreview = ExpertBoardOverlayPreview(
                        originQ = u.displayHexQ,
                        originR = u.displayHexR,
                        targetQ = hq,
                        targetR = hr,
                        maxRangeMeters = u.moveSpeedMeters,
                        shapeKind = "move",
                        blockedReason = tile.label,
                        label = "⛔ ${tile.label.substringBefore("（")}"
                    )
                    tvSrpgTapHint.text = "⛔ Hex($hq,$hr) は【${tile.label}】のため進入できません。道路・橋・平地をタップしてください。"
                    refreshUi()
                    return
                }

                val limCap = min(3, u.moveSpeedMeters)
                val normCap = u.moveSpeedMeters
                val fullCap = u.moveSpeedMeters * 3

                val bfsPath = engine.terrainMap.findShortestPassablePath(
                    u.hexQ, u.hexR, hq, hr, canFly, fullCap + 8
                )
                if (bfsPath == null) {
                    pendingMovePreviewHex = null
                    tvSrpgTapHint.text = "⛔ 建物や水路に阻まれており、そのヘクスへの移動ルートがありません。"
                    refreshUi()
                    return
                }

                val distM = (bfsPath.size - 1).coerceAtLeast(0)

                // すでにプレビュー中の同じヘクスをもう一度タップした場合は最適移動モードで即確定！
                if (pendingMovePreviewHex == tappedCoord && distM <= fullCap) {
                    val autoMode = when {
                        distM <= limCap -> MoveType.LIMITED
                        distM <= normCap -> MoveType.NORMAL
                        else -> MoveType.FULL
                    }
                    executeConfirmedTapMove(u, autoMode, tappedCoord)
                    return
                }

                val visualPath = bfsPath.toMutableList().apply {
                    if (isNotEmpty()) set(0, HexCoord(u.displayHexQ, u.displayHexR))
                }
                pendingMovePreviewHex = if (distM <= fullCap) tappedCoord else null
                srpgBoardView.overlayPreview = ExpertBoardOverlayPreview(
                    originQ = u.displayHexQ,
                    originR = u.displayHexR,
                    targetQ = hq,
                    targetR = hr,
                    maxRangeMeters = normCap,
                    shapeKind = "move",
                    blockedReason = if (distM > fullCap) "移動力超過" else null,
                    label = if (distM > fullCap) "⛔ 距離超過(${distM}m > 全力${fullCap}m)" else "👣 ${distM}m [${tile.label.substringBefore("（")}]",
                    stepPath = visualPath
                )
                tvSrpgTapHint.text = if (distM > fullCap) {
                    "⛔ 障害物迂回で ${distM}m かかります（全力移動上限 ${fullCap}m）"
                } else {
                    "👣 到達先プレビュー中（${distM}m）：下の確定ボタンを押すか、同じマスをもう一度タップすると移動します！"
                }
                refreshUi()
            }
            else -> {}
        }
    }

    private fun handleSrpgUnitTokenTapped(tapped: CombatUnit) {
        if (!engine.isExpertCombatMode) return
        val active = engine.activeUnit()
        if (engine.phase in setOf(CombatPhase.SETUP, CombatPhase.PREP, CombatPhase.DEPLOY_FIRST, CombatPhase.DEPLOY_SECOND)) {
            if (tapped.isAlly) {
                tvSrpgTapHint.text = "📍 ${tapped.name} を選択中：盤面の空マスをタップすると初期座標を変更できます"
            } else {
                tvSrpgTapHint.text = "👁 敵『${tapped.name}』座標(${ExpertCombatRules.fmtCoord(tapped.expertX)},${ExpertCombatRules.fmtCoord(tapped.expertY)}) ${tapped.hpSummary()}"
            }
            return
        }
        if (active == null || !active.isAlly || engine.phase !in setOf(CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND)) {
            tvSrpgTapHint.text = "📊 ${tapped.name} ${engine.unitLocationLabel(tapped)} ${tapped.hpSummary()}"
            return
        }
        if (tapped.id == active.id) {
            tvSrpgTapHint.text = "▶ 手番中：${active.name} ${engine.unitLocationLabel(active)} 移動力:${active.moveSpeedMeters}m"
            return
        }

        val distM = ExpertCombatRules.unitDistanceCeil(active, tapped, engine.expertSkirmishAreas)
        val w = active.currentWeapon()
        val coverErr = ExpertCombatRules.checkLineOfSightCover(active, tapped.expertX, tapped.expertY, tapped, engine.units, engine.expertSkirmishAreas, engine.terrainMap)
        val strayWarn = !tapped.isAlly && w.attackKind != "melee" && tapped.skirmishAreaId != null &&
            active.skirmishAreaId != tapped.skirmishAreaId && !active.hasTargeting

        srpgBoardView.overlayPreview = ExpertBoardOverlayPreview(
            originX = active.expertX,
            originY = active.expertY,
            targetX = tapped.expertX,
            targetY = tapped.expertY,
            maxRangeMeters = if (w.attackKind == "melee") 0 else w.rangeMeters,
            shapeKind = if (w.attackKind == "melee") "melee" else "shoot",
            blockedReason = if (w.attackKind != "melee") coverErr else null,
            strayShotWarning = strayWarn,
            label = "${tapped.name} (${distM}m)"
        )
        srpgBoardView.invalidate()

        val coverTxt = if (coverErr != null) "⛔遮蔽あり" else "視線良好"
        tvSrpgTapHint.text = "🎯 ${tapped.name} まで ${distM}m ｜ $coverTxt${if (strayWarn) " ｜ ⚠誤射注意" else ""}"

        if (!tapped.isAlly) {
            val quickActs = mutableListOf<Pair<String, () -> Unit>>()
            val reachErr = engine.canWeaponReach(active, tapped, w)
            if (reachErr == null) {
                quickActs.add("⚔ 武器『${w.name}』で ${tapped.name} を攻撃する（距離${distM}m）" to {
                    val res = engine.performWeaponAttack(active, tapped, 0)
                    srpgBoardView.overlayPreview = null
                    if (res !in listOf("HIT", "MISS", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (active.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                })
            } else if (w.attackKind == "melee" && active.movedThisTurn == MoveType.NONE && distM <= active.moveSpeedMeters) {
                val mvKind = if (distM <= min(3, active.moveSpeedMeters)) MoveType.LIMITED else MoveType.NORMAL
                quickActs.add("🏃⚔ ${tapped.name} へ${mvKind.label}(${distM}m)で接敵し、そのまま『${w.name}』で近接攻撃！" to {
                    val mvRes = engine.moveUnit2d(active, mvKind, tapped.expertX, tapped.expertY)
                    if (mvRes != "OK") {
                        Toast.makeText(this, mvRes, Toast.LENGTH_LONG).show()
                    } else {
                        val atkTarget = if (engine.canWeaponReach(active, tapped, w) == null) tapped
                        else engine.activeEnemies().firstOrNull { engine.canWeaponReach(active, it, w) == null }
                        if (atkTarget != null) {
                            val atkRes = engine.performWeaponAttack(active, atkTarget, 0)
                            if (atkRes !in listOf("HIT", "MISS", "FUMBLE")) Toast.makeText(this, atkRes, Toast.LENGTH_LONG).show()
                        }
                        if (active.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    }
                    srpgBoardView.overlayPreview = null
                    refreshUi()
                })
            }
            if (engine.getUsableMagicsForUnit(active).isNotEmpty()) {
                quickActs.add("✨ ${tapped.name}（距離${distM}m）を優先対象にして魔法を選ぶ" to {
                    lastTargetIdByCaster[casterHistoryKey(active)] = tapped.id
                    showMagicDialog()
                })
            }
            if (quickActs.isNotEmpty()) {
                StyledChoiceDialog.show(
                    context = this,
                    title = "🎯 ターゲット：${tapped.name}（距離 ${distM}m）",
                    subtitle = "${tapped.hpSummary()} ｜ $coverTxt${if (reachErr != null && w.attackKind != "melee") "\n※武器射撃: $reachErr" else ""}",
                    options = quickActs.map { it.first }
                ) { qIdx ->
                    quickActs[qIdx].second.invoke()
                }
            }
        }
    }

    private fun showExpert2dMoveDialog(u: CombatUnit) {
        val limCap = min(3, u.moveSpeedMeters)
        val normCap = u.moveSpeedMeters
        val fullCap = u.moveSpeedMeters * 3
        val acts = mutableListOf<Pair<String, () -> String>>()

        acts.add("📍 その場で制限移動（0m・座標維持：魔法・射撃・呪歌が可能）" to {
            engine.moveUnit2d(u, MoveType.LIMITED, u.expertX, u.expertY)
        })

        for (e in engine.activeEnemies()) {
            val d = ExpertCombatRules.unitDistanceCeil(u, e, engine.expertSkirmishAreas)
            if (d in 1..limCap) {
                acts.add("⚔ 敵『${e.name}』へ制限移動(${d}m)で接敵（魔法・マルチアクションも可！）" to {
                    engine.moveUnit2d(u, MoveType.LIMITED, e.expertX, e.expertY)
                })
            } else if (d in (limCap + 1)..normCap) {
                acts.add("🏃⚔ 敵『${e.name}』へ通常移動(${d}m≦${normCap}m)で接敵・乱戦突入" to {
                    engine.moveUnit2d(u, MoveType.NORMAL, e.expertX, e.expertY)
                })
            } else if (d in (normCap + 1)..fullCap) {
                acts.add("⚡ 敵『${e.name}』へ全力移動(${d}m≦${fullCap}m)で肉薄（主動作終了・回避-4）" to {
                    engine.moveUnit2d(u, MoveType.FULL, e.expertX, e.expertY)
                })
            }
        }

        if (limCap > 0) {
            val rq = u.hexQ + (limCap / 2)
            val rr = u.hexR - limCap
            val exactD = HexCoord.distance(u.hexQ, u.hexR, rq, rr)
            acts.add("👣 後方へ ${exactD}m（${exactD}ヘクス）制限移動（射撃・魔法の間合い調整）" to {
                engine.moveUnit2d(u, MoveType.LIMITED, rq.toDouble(), rr.toDouble())
            })
        }
        run {
            val rq = u.hexQ + (normCap / 2)
            val rr = u.hexR - normCap
            val exactD = HexCoord.distance(u.hexQ, u.hexR, rq, rr)
            acts.add("🏃 後方へ ${exactD}m（${exactD}ヘクス）通常移動（後退・乱戦離脱）" to {
                engine.moveUnit2d(u, MoveType.NORMAL, rq.toDouble(), rr.toDouble())
            })
        }
        run {
            val fullStep = normCap * 2
            val rq = u.hexQ + (fullStep / 2)
            val rr = u.hexR - fullStep
            val exactD = HexCoord.distance(u.hexQ, u.hexR, rq, rr)
            acts.add("⚡ 後方へ ${exactD}m（${exactD}ヘクス）全力移動（緊急退避・超過乱戦からの無準備離脱：ET p.81）" to {
                engine.moveUnit2d(u, MoveType.FULL, rq.toDouble(), rr.toDouble())
            })
        }

        if (u.hasChickenBeltItem && u.skirmishAreaId != null) {
            acts.add("🐔 〈チキンベルト〉起動（離脱準備なしで後方20mへ緊急射出脱出／落下20点D：ET p.146）" to {
                engine.useChickenBeltEscape(u)
            })
        }

        StyledChoiceDialog.show(
            context = this,
            title = "👣 ${u.name} の2D移動（現在 ${engine.unitLocationLabel(u)}）",
            subtitle = "移動力: 制限${limCap}m / 通常${normCap}m / 全力${fullCap}m（2D盤面の空マスを直接タップしても自由な座標へ移動できます）",
            options = acts.map { it.first }
        ) { idx ->
            val res = acts[idx].second.invoke()
            srpgBoardView.overlayPreview = null
            if (res != "OK") Toast.makeText(this, res, Toast.LENGTH_LONG).show()
            else if (u.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
            refreshUi()
        }
    }

    private fun promptExpert2dMagicTargetAndCast(
        caster: CombatUnit,
        magic: MasterMagic,
        candidates: List<CombatUnit>,
        lastTid: String?
    ) {
        val baseGeom = ExpertCombatRules.parseSpellGeometry(magic)
        val canExpandRange = !magic.isAuxiliaryMagic && baseGeom.baseRangeMeters in 1..100 &&
            (caster.hasFeat("魔法拡大/距離") || caster.hasFeat("魔法拡大／距離") || caster.hasFeat("魔法拡大すべて"))
        val canExpandArea = !magic.isAuxiliaryMagic && baseGeom.aoeRadiusMeters > 0 &&
            (caster.hasFeat("魔法拡大/範囲") || caster.hasFeat("魔法拡大／範囲") || caster.hasFeat("魔法拡大すべて"))
        val canUseMeasuringWand = caster.hasMeasuringWandItem && baseGeom.shapeKind in setOf("pierce", "breakthrough")

        var rangeMult = 1
        var areaPlus = 0
        var customWandOrigin: Pair<Double, Double>? = null

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val tvGeomInfo = TextView(this).apply {
            textSize = 11.2f
            setTextColor(Color.parseColor("#BAE6FD"))
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        fun refreshGeomSummary() {
            val g = ExpertCombatRules.parseSpellGeometry(magic, rangeMult, areaPlus)
            val shapeJa = when (g.shapeKind) {
                "shoot" -> "形状:射撃（遮蔽・誤射判定あり）"
                "point" -> "形状:起点指定（誤射なし・遮蔽判定あり）"
                "pierce" -> "形状:貫通（幅2m直線・巻き込み1d6）"
                "breakthrough" -> "形状:突破（幅2m直線＋術者が終点へ移動）"
                "touch" -> "射程:接触（0m／乱戦）"
                else -> "術者起点"
            }
            val aoeJa = if (g.aoeRadiusMeters > 0) " ｜ 範囲:半径${g.aoeRadiusMeters}m" else ""
            val wandJa = customWandOrigin?.let { " ｜ 🪄起点(${it.first.toInt()}m,${it.second.toInt()}m)" } ?: ""
            tvGeomInfo.text = "📐 実効射程:${g.baseRangeMeters}m ｜ $shapeJa$aoeJa$wandJa"
        }
        refreshGeomSummary()
        header.addView(tvGeomInfo)

        if (canExpandRange) {
            header.addView(CheckBox(this).apply {
                text = "《魔法拡大／距離》射程を2倍（${baseGeom.baseRangeMeters * 2}m）に拡大（消費MP×2）"
                textSize = 11.2f
                setTextColor(Color.WHITE)
                setOnCheckedChangeListener { _, checked ->
                    rangeMult = if (checked) 2 else 1
                    refreshGeomSummary()
                }
            })
        }
        if (canExpandArea) {
            header.addView(CheckBox(this).apply {
                text = "《魔法拡大／範囲》効果半径を +1m（半径${baseGeom.aoeRadiusMeters + 1}m）に拡大（消費MP×2）"
                textSize = 11.2f
                setTextColor(Color.WHITE)
                setOnCheckedChangeListener { _, checked ->
                    areaPlus = if (checked) 1 else 0
                    refreshGeomSummary()
                }
            })
        }
        if (canUseMeasuringWand) {
            header.addView(CheckBox(this).apply {
                text = "🪄 〈測量のワンド〉使用：術者の横3m（側面角度）を貫通起点にする（ET p.127）"
                textSize = 11.2f
                setTextColor(Color.parseColor("#FDE047"))
                setOnCheckedChangeListener { _, checked ->
                    customWandOrigin = if (checked) (caster.expertX + 3.0 to caster.expertY) else null
                    refreshGeomSummary()
                }
            })
        }

        val labels = candidates.map { t ->
            val mark = if (t.id == lastTid) "★前回 " else ""
            val d = ExpertCombatRules.unitDistanceCeil(caster, t, engine.expertSkirmishAreas)
            val cover = if (!baseGeom.isTouch && !baseGeom.isSelfOrigin) {
                ExpertCombatRules.checkLineOfSightCover(caster, t.expertX, t.expertY, t, engine.units, engine.expertSkirmishAreas, engine.terrainMap)
            } else null
            val statusBadge = when {
                d > baseGeom.baseRangeMeters * 2 -> "×射程外(${d}m)"
                d > baseGeom.baseRangeMeters -> "△拡大距離で可(${d}m)"
                cover != null -> "⛔遮蔽(${d}m)"
                else -> "○射程内(${d}m)"
            }
            "$mark${t.name} [$statusBadge] ${engine.unitLocationLabel(t)} ${t.hpSummary()}"
        }

        StyledChoiceDialog.show(
            context = this,
            title = "✨ 【${magic.name}】熟練2Dターゲット選択",
            headerView = header,
            options = labels
        ) { tIdx ->
            val chosenTarget = candidates[tIdx]
            val g = ExpertCombatRules.parseSpellGeometry(magic, rangeMult, areaPlus)
            val (ox, oy) = customWandOrigin ?: (caster.expertX to caster.expertY)
            val (tx, ty) = ExpertCombatRules.effectiveAoeCoord(chosenTarget, engine.expertSkirmishAreas)

            srpgBoardView.overlayPreview = ExpertBoardOverlayPreview(
                originX = ox,
                originY = oy,
                targetX = tx,
                targetY = ty,
                maxRangeMeters = g.baseRangeMeters,
                shapeKind = g.shapeKind,
                aoeRadiusMeters = g.aoeRadiusMeters,
                label = "✨${magic.name}"
            )
            srpgBoardView.invalidate()

            recordRecentMagicUse(caster, magic, chosenTarget.id)
            val res = engine.castMagic(
                caster = caster,
                magic = magic,
                target = chosenTarget,
                isPrep = false,
                rangeExpandMult = rangeMult,
                areaExpandSteps = areaPlus,
                customOriginCoord = customWandOrigin
            )
            if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
            else if (caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
            refreshUi()
        }
    }

    private fun showEtTreasureSetupDialog() {
        val foes = engine.enemies()
        if (foes.isEmpty()) {
            Toast.makeText(this, "先に「＋敵魔物(DB)」で敵を追加してください", Toast.LENGTH_SHORT).show()
            return
        }
        val partySumLv = engine.combatantAllies().sumOf { it.level }.coerceAtLeast(1)
        val recRange = EpicTreasuryCatalog.recommendedTreasurePoints(partySumLv)
        val curTotalTp = foes.sumOf { e -> e.treasureEnhancements.sumOf { it.points } }

        val topChoices = mutableListOf<String>()
        topChoices.add("⚡ パーティ総Lv($partySumLv)の推奨目安【${recRange.first}〜${recRange.last}pt】で敵を自動トレジャー強化")
        foes.forEach { e ->
            val cur = if (e.treasureEnhancements.isEmpty()) "未強化"
            else e.treasureEnhancements.joinToString(" / ") { it.displayBadge() }
            topChoices.add("👹 ${e.name} (Lv.${e.level}) にトレジャー強化を追加・編集\n現在: $cur")
        }
        if (curTotalTp > 0) {
            topChoices.add("🧹 すべてのトレジャー強化を解除（現在計 ${curTotalTp}pt）")
        }

        StyledChoiceDialog.show(
            context = this,
            title = "💎 ETトレジャー強化（エピックトレジャリー p.59〜60）",
            subtitle = "強化した魔物を撃破すると消費ポイント分のTPを獲得し、戦闘終了後に全13種トレジャードロップ表(A1〜L)を振れます！（現在設定計: ${curTotalTp}pt）",
            options = topChoices
        ) { pick ->
            when {
                pick == 0 -> {
                    foes.forEach { it.treasureEnhancements.clear() }
                    var budget = ((recRange.first + recRange.last) / 2).coerceAtLeast(2)
                    val kinds = EpicTreasuryCatalog.TreasureEnhanceKind.entries
                    var guard = 0
                    while (budget > 0 && guard < 20) {
                        guard++
                        val targetFoe = foes.maxByOrNull { it.level } ?: foes.first()
                        val k = kinds.random()
                        val tier = k.validPoints.filter { it <= budget }.maxOrNull() ?: break
                        targetFoe.treasureEnhancements.add(EpicTreasuryCatalog.MonsterTreasureEnhancement(k, tier))
                        budget -= tier
                    }
                    val totalNow = foes.sumOf { e -> e.treasureEnhancements.sumOf { it.points } }
                    engine.log("💎 敵陣営へ計 ${totalNow}pt のETトレジャー強化を付与しました！")
                    refreshUi()
                }
                curTotalTp > 0 && pick == topChoices.lastIndex -> {
                    foes.forEach { it.treasureEnhancements.clear() }
                    engine.log("🧹 敵のETトレジャー強化をすべて解除しました。")
                    refreshUi()
                }
                else -> {
                    val foe = foes[pick - 1]
                    val kinds = EpicTreasuryCatalog.TreasureEnhanceKind.entries
                    StyledChoiceDialog.show(
                        context = this,
                        title = "${foe.name} に付与するトレジャー強化能力（全8種）",
                        options = kinds.map { "${it.label}（選択可能pt: ${it.validPoints.joinToString("/")}）" }
                    ) { kIdx ->
                        val chosenKind = kinds[kIdx]
                        StyledChoiceDialog.show(
                            context = this,
                            title = "${chosenKind.label} の強化ポイント段階を選択",
                            options = chosenKind.validPoints.map { pt -> chosenKind.summaryForPoints(pt) }
                        ) { tIdx ->
                            val pt = chosenKind.validPoints[tIdx]
                            foe.treasureEnhancements.add(EpicTreasuryCatalog.MonsterTreasureEnhancement(chosenKind, pt))
                            engine.log("💎 ${foe.name} に【${chosenKind.summaryForPoints(pt)}】を付与しました！")
                            refreshUi()
                        }
                    }
                }
            }
        }
    }

    private fun showEtTreasureDropDialog() {
        val remTp = engine.remainingTreasurePoints()
        val tableSpecs = listOf(
            Triple("A", 1, "トレジャードロップA表（1pt：1dでA1[売却品]/A2[消耗品]を自動振分）"),
            Triple("B", 2, "トレジャードロップB表（2pt：消耗品・マナチャージクリスタル等）"),
            Triple("C", 3, "トレジャードロップC表（3pt：魔香草・魔晶石5点・魔符+1等）"),
            Triple("D", 4, "トレジャードロップD表（4pt：スカーレットポーション・武器防具等）"),
            Triple("E", 6, "トレジャードロップE表（6pt：ポイントガード・知性の指輪等）"),
            Triple("F", 8, "トレジャードロップF表（8pt：魔晶石10点・ひらめき眼鏡・アイアンボックス等）"),
            Triple("G", 10, "トレジャードロップG表（10pt：デクスタリティP・信念のリング等）"),
            Triple("H", 12, "トレジャードロップH表（12pt：チンクエディア・ブラックベルト・ラル＝ヴェイネ等）"),
            Triple("I", 16, "トレジャードロップI表（16pt：魔晶石15点・魔符+3・アイソアーマスク等）"),
            Triple("J", 20, "トレジャードロップJ表（20pt：魔法の＋1武器・スピードP・熱狂の酒等）"),
            Triple("K", 25, "トレジャードロップK表（25pt：大きな手袋・女神のヴェール・ラル＝ヴェイネ金鎖等）"),
            Triple("L", 40, "トレジャードロップL表（40pt：イグニダイト加工武器・マナタイト鎧・真ブラックベルト等）")
        )

        val labels = tableSpecs.map { (_, cost, desc) ->
            val affordMark = if (remTp >= cost) "💎消費可" else "🎲GMボーナス試振"
            "[$affordMark / ${cost}pt] $desc"
        }

        StyledChoiceDialog.show(
            context = this,
            title = "🎁 ETトレジャードロップ表（保有TP: ${remTp}pt / 累計獲得: ${engine.earnedTreasurePoints}pt）",
            subtitle = "エピックトレジャリー p.61〜65 全13表（A1/A2〜L）完全収録。獲得した財宝はそのまま味方PCの所持品へ自動付与できます！",
            options = labels
        ) { idx ->
            val (code, cost, _) = tableSpecs[idx]
            if (remTp >= cost) {
                engine.spentTreasurePoints += cost
            }
            val rolled = EpicTreasuryCatalog.rollTreasureTable(code)
            engine.log("🎁 [ETトレジャードロップ] ${rolled.rollText} ⇒ 〈${rolled.resolvedItemName}〉×${rolled.quantity}（${rolled.categoryLabel}）")

            val pcs = CharacterRepository.loadPartyMembers(this).ifEmpty { CharacterRepository.loadAll(this) }
            if (pcs.isEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("🎁 トレジャードロップ結果")
                    .setMessage("${rolled.rollText}\n\n獲得財宝: 〈${rolled.resolvedItemName}〉×${rolled.quantity}（${rolled.categoryLabel}）")
                    .setPositiveButton("OK", null)
                    .show()
                refreshUi()
                return@show
            }

            StyledChoiceDialog.show(
                context = this,
                title = "🎁 〈${rolled.resolvedItemName}〉×${rolled.quantity} を誰の所持品へ追加しますか？",
                subtitle = "${rolled.rollText}（分類: ${rolled.categoryLabel}）",
                options = pcs.map { "🎒 ${it.characterName}（Lv.${it.adventurerLevel()} / 所持金 ${it.money}G）に付与" }
            ) { pcIdx ->
                val msg = EpicTreasuryCatalog.grantRolledTreasureToPc(this, db, pcs[pcIdx], rolled)
                engine.log("  $msg")
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                refreshUi()
            }
        }
    }


    // =========================================================================
    // デーモンルーラー【異界の門】魔神召喚・1d6魔神行動表・キャンセル・送還ダイアログ
    // =========================================================================
    private fun showDemonSummonPickerDialog(summoner: CombatUnit) {
        val demLv = summoner.skillLv("lvDem")
        val maxSummonLv = (demLv + 2).coerceAtMost(16)
        val candidates = MonstrousLoreCatalog.summonableDemonsForLevel(
            maxDemonLevel = maxSummonLv,
            allowLaguadlog16 = demLv >= 14
        )
        val labels = candidates.map { d ->
            val overWarn = if (d.level > demLv) " ★格上(要送還供物${d.returnOfferingG}G)" else ""
            "Lv.${d.level} ${d.name}（消費MP:${d.summonMp} / 打消MP:${d.cancelMp} / 精抵:${d.mndResistFixed}）${overWarn}\n  ${d.rows.joinToString(" ｜ ") { "${it.rollRangeLabel}:${it.actionTitle}" }}"
        }
        StyledChoiceDialog.show(
            context = this,
            title = "🚪 【異界の門】召喚する魔神を選択（現在MP:${summoner.primaryPart().currentMp} / 召異Lv.${demLv}）",
            options = labels
        ) { idx ->
            val chosen = candidates[idx]
            val res = engine.summonDemonViaGate(summoner, chosen, useCrystal = true)
            if (res != "OK") {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                refreshUi()
                return@show
            }
            refreshUi()
            // ML p.26: 呼び出されたラウンドから手番終了直後に魔神行動表で行動！
            showSummonedDemon1d6Dialog(summoner, chosen, finishSummonerTurnAfter = summoner.hasActed)
        }
    }

    private fun showSummonedDemon1d6Dialog(
        summoner: CombatUnit,
        demon: MonstrousLoreCatalog.SummonableDemonSpec,
        forcedRoll: Int? = null,
        finishSummonerTurnAfter: Boolean = false
    ) {
        val d6 = forcedRoll ?: kotlin.random.Random.nextInt(1, 7)
        val row = demon.rowForRoll(d6)
        val opts = mutableListOf<Pair<String, () -> Unit>>()

        opts.add("😈 この行動を実行する：${row.compactSummary()}" to {
            val needManualPick = row.targetMode in setOf("ANY_1", "ANY_2", "ANY_3", "ANY_5", "ALLY_1")
            val pool = if (row.targetMode == "ALLY_1") engine.activeAllies() else engine.activeEnemies()
            if (needManualPick && pool.size > 1) {
                StyledChoiceDialog.show(
                    context = this,
                    title = "🎯 『${demon.name}』の【${row.actionTitle}】対象を選択",
                    options = pool.map { "${it.name} [${engine.areaDisplayName(it.area)}] ${it.hpSummary()}" }
                ) { tIdx ->
                    val primary = pool[tIdx]
                    val maxCnt = when (row.targetMode) {
                        "ANY_2" -> 2; "ANY_3" -> 3; "ANY_5" -> 5; else -> 1
                    }
                    val targetList = (listOf(primary) + pool.filter { it.id != primary.id }).take(maxCnt)
                    engine.executeSummonedDemonRow(summoner, demon, d6, row, targetList)
                    afterDemonActionStep(summoner, demon, finishSummonerTurnAfter)
                }
            } else {
                engine.executeSummonedDemonRow(summoner, demon, d6, row, pool.take(1))
                afterDemonActionStep(summoner, demon, finishSummonerTurnAfter)
            }
        })

        if (summoner.demonRecommandReady) {
            opts.add("🔄 【リコマンド】を使用して1d6を振り直す" to {
                summoner.demonRecommandReady = false
                engine.log("  🔄 ${summoner.name}: 【リコマンド】で『${demon.name}』の行動表出目[${d6}]を振り直し！")
                showSummonedDemon1d6Dialog(summoner, demon, forcedRoll = null, finishSummonerTurnAfter = finishSummonerTurnAfter)
            })
        }

        opts.add("⏹ 魔神の行動をキャンセルする（消費MP:${demon.cancelMp}点・ML p.26）" to {
            val res = engine.cancelSummonedDemonAction(summoner, d6, row)
            if (res != "OK") {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                showSummonedDemon1d6Dialog(summoner, demon, forcedRoll = d6, finishSummonerTurnAfter = finishSummonerTurnAfter)
            } else {
                afterDemonActionStep(summoner, demon, finishSummonerTurnAfter)
            }
        })

        StyledChoiceDialog.show(
            context = this,
            title = "🎲 魔神行動表ロール：Lv.${demon.level} ${demon.name} ⇒ 出目【${d6}】",
            options = opts.map { it.first }
        ) { pick ->
            opts[pick].second.invoke()
        }
    }

    private fun afterDemonActionStep(
        summoner: CombatUnit,
        demon: MonstrousLoreCatalog.SummonableDemonSpec,
        finishSummonerTurnAfter: Boolean
    ) {
        if (summoner.demonBranchReady && engine.phase != CombatPhase.FINISHED) {
            summoner.demonBranchReady = false
            engine.log("  🌿 【ブランチ】発動！『${demon.name}』が続けて2回目の行動を行います！")
            showSummonedDemon1d6Dialog(summoner, demon, forcedRoll = null, finishSummonerTurnAfter = finishSummonerTurnAfter)
            return
        }
        if (finishSummonerTurnAfter && summoner.hasActed && engine.phase != CombatPhase.FINISHED) {
            engine.finishCurrentUnitTurn()
        }
        refreshUi()
    }

    private fun showSummonedDemonDismissDialog(
        summoner: CombatUnit,
        demon: MonstrousLoreCatalog.SummonableDemonSpec
    ) {
        val demLv = summoner.skillLv("lvDem")
        val higher = demon.level > demLv
        val choices = mutableListOf<Pair<String, Boolean>>()
        if (!higher) {
            choices.add("🎲 送還供物なしで「送還判定」を行う（コスト0G ／ 目標:精神抵抗${demon.mndResistFixed}超え）" to false)
            choices.add("🕯 送還供物（${demon.returnOfferingG}G相当）を使用して【自動成功】で送還する" to true)
        } else {
            choices.add("🕯 送還供物（${demon.returnOfferingG}G相当・必須）を捧げて「送還判定（+4ボーナス）」を行う" to true)
        }
        StyledChoiceDialog.show(
            context = this,
            title = "🔮 魔神『${demon.name}(Lv.${demon.level})』の送還（返還予定MP:+${summoner.demonDirectMpSpent}）",
            options = choices.map { it.first }
        ) { idx ->
            val useOff = choices[idx].second
            val report = engine.dismissSummonedDemon(summoner, useReturnOffering = useOff)
            refreshUi()
            AlertDialog.Builder(this)
                .setTitle("🔮 魔神送還結果")
                .setMessage(report)
                .setPositiveButton("OK", null)
                .show()
        }
    }

}
