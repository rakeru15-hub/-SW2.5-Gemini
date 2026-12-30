package com.example.sw25floating.combat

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
import com.example.sw25floating.character.CharacterRepository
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

    private lateinit var panelSetup: LinearLayout
    private lateinit var panelPrep: LinearLayout
    private lateinit var panelDeploy: LinearLayout
    private lateinit var panelAllyCommand: LinearLayout
    private lateinit var panelEnemyCommand: LinearLayout
    private lateinit var panelFinished: LinearLayout
    private lateinit var btnToggleFixed: Button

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
        }

        activeWorldPayload = intent.getStringExtra(EXTRA_WORLD_ENCOUNTER_JSON)
            ?.let { WorldCombatPayload.fromJsonString(it) }
        activeScenarioJson = intent.getStringExtra(EXTRA_SCENARIO_BATTLE_JSON)
            ?.takeIf { it.isNotBlank() }
            ?.let { try { JSONObject(it) } catch (_: Exception) { null } }

        bindViews()
        setupListeners()
        initDefaultRoster()
        refreshUi()
    }

    private fun bindViews() {
        tvBattlefield = findViewById(R.id.tv_combat_field)
        tvCombatLog = findViewById(R.id.tv_combat_log)
        svCombatLog = findViewById(R.id.sv_combat_log)
        tvTurnPrompt = findViewById(R.id.tv_turn_prompt)

        panelSetup = findViewById(R.id.panel_setup)
        panelPrep = findViewById(R.id.panel_prep)
        panelDeploy = findViewById(R.id.panel_deploy)
        panelAllyCommand = findViewById(R.id.panel_ally_command)
        panelEnemyCommand = findViewById(R.id.panel_enemy_command)
        panelFinished = findViewById(R.id.panel_finished)
        btnToggleFixed = findViewById(R.id.btn_toggle_monster_fixed)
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
            AlertDialog.Builder(this)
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
        AlertDialog.Builder(this)
            .setTitle("味方PCを戦闘に追加")
            .setItems(names) { _, which ->
                val added = engine.addAllyFromSheet(sortedSaved[which])
                engine.log("味方追加: ${added.name}（${added.race} / 特技:${added.learnedFeats.size}）")
                refreshUi()
            }
            .setNeutralButton("📚 サンプル/フェロー追加") { _, _ ->
                AlertDialog.Builder(this)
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
        AlertDialog.Builder(this)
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
                AlertDialog.Builder(this)
                    .setTitle("追加する魔物を選択（${cnt}体 / かけら${shards}個）")
                    .setItems(labels) { _, which ->
                        val chosen = shown[which]
                        engine.addEnemyFromMonster(chosen, cnt, shards)
                        engine.log("敵追加: ${chosen.name}[知能:${chosen.intelligence}] ×${cnt}体" + if (shards > 0) "（剣のかけら${shards}個）" else "")
                        refreshUi()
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
        AlertDialog.Builder(this)
            .setTitle("《かばう》を実行する味方（習得者のみ）")
            .setItems(coverers.map { it.name }.toTypedArray()) { _, aIdx ->
                val actor = coverers[aIdx]
                val others = engine.allies().filter { it.id != actor.id }
                if (others.isEmpty()) return@setItems
                AlertDialog.Builder(this)
                    .setTitle("${actor.name} がかばう対象")
                    .setItems(others.map { it.name }.toTypedArray()) { _, tIdx ->
                        engine.declareCover(actor, others[tIdx])
                        refreshUi()
                    }.show()
            }.show()
    }

    private fun showPrepBuffDialog() {
        val allies = engine.allies()
        AlertDialog.Builder(this)
            .setTitle("△戦闘準備を行う味方を選択")
            .setItems(allies.map { "${it.name} (${it.hpSummary()})" }.toTypedArray()) { _, idx ->
                showSubActionMenuFor(allies[idx], isPrep = true)
            }.show()
    }

    private fun showDeployToggleDialog() {
        val allies = engine.allies()
        val labels = allies.map { "${it.name} : 現在【${it.area.label}】" }.toTypedArray()
        AlertDialog.Builder(this)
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
        AlertDialog.Builder(this)
            .setTitle("行動する味方を選択（同陣営内は任意順）")
            .setItems(avail.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, idx ->
                engine.selectActiveUnit(avail[idx])
                refreshUi()
            }.show()
    }

    // =========================================================================
    // 移動コマンド
    // =========================================================================
    private fun showMoveDialog() {
        val u = engine.activeUnit() ?: return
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
        AlertDialog.Builder(this)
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
            AlertDialog.Builder(this)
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
        val areas = listOf(BasicArea.FRONTLINE, BasicArea.ENEMY_BACK, BasicArea.ALLY_BACK)
            .filter { abs(it.ordinal - u.area.ordinal) <= 1 && engine.activeEnemies().any { e -> e.area == it } }
        if (areas.isEmpty()) {
            Toast.makeText(this, "射程内に敵がいるエリアがありません", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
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
            AlertDialog.Builder(this)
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
                    AlertDialog.Builder(this@CombatActivity)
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
            "$mark ${it.name} [${it.area.label}] ${it.hpSummary()}"
        }.toTypedArray()

        val titleBullet = if (bullet != null) "【${bullet.magicName}】" else if (u.use2dFlatDamage) "2d+${w.db}" else "k${w.k}@${w.crit}"
        val builder = AlertDialog.Builder(this)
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
                AlertDialog.Builder(this)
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
                "$mark${it.name} [${it.area.label}] ${it.hpSummary()}"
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
            val labels = candidates.map {
                val mark = if (it.id == lastTid) "★前回対象 " else ""
                "$mark${it.name} [${it.area.label}] ${it.hpSummary()}"
            }.toTypedArray()
            AlertDialog.Builder(this)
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
                        AlertDialog.Builder(this)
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

        // 7.2 騎獣・ゴーレム固有特殊能力（火炎ブレス・電光・氷雪ブレス・テイルスイング・渾身攻撃・レーザーガン等）
        if (!isPrep && (u.companionType == "golem" || u.companionType == "mount")) {
            for (ca in engine.availableCompanionSpecialActions(u)) {
                entries.add(ca.label to {
                    when {
                        ca.needsEnemyTarget -> {
                            val foes = engine.activeEnemies()
                            if (foes.isEmpty()) {
                                Toast.makeText(this, "対象の敵がいません", Toast.LENGTH_SHORT).show()
                            } else {
                                AlertDialog.Builder(this)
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
                                AlertDialog.Builder(this)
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
                        AlertDialog.Builder(this)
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

        // 7.5 アウトロープロファイルブック選択ルール「剣の恩寵」（1セッション1回：自身+4［失敗時温存］／他者支援+2）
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
                    AlertDialog.Builder(this)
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
                    AlertDialog.Builder(this)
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
                AlertDialog.Builder(this)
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

        // 9. 所持ポーション使用
        if (!isPrep && u.combatPotions.isNotEmpty()) {
            val modeTag = if (u.hasFeat("ポーションマスター")) "補助:ポーションマスター" else "主動作"
            for ((pName, qty) in u.combatPotions) {
                if (qty <= 0) continue
                entries.add("🧪 [$modeTag] 〈$pName〉×$qty を使用" to {
                    val sameAreaAllies = engine.allies().filter { it.area == u.area }
                    AlertDialog.Builder(this)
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

        AlertDialog.Builder(this)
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

        AlertDialog.Builder(this)
            .setTitle("賦術【$clean】のカードランクと動作（消費:${color}×$amt）")
            .setItems(options.map { it.first }.toTypedArray()) { _, oIdx ->
                val (_, rank, asAux) = options[oIdx]
                AlertDialog.Builder(this)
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
        AlertDialog.Builder(this)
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

    private fun refreshUi() {
        tvBattlefield.text = engine.formatBattlefieldText()
        tvCombatLog.text = engine.logs.joinToString("\n")
        svCombatLog.post { svCombatLog.fullScroll(View.FOCUS_DOWN) }
        btnToggleFixed.text = if (engine.useMonsterFixedValue) "敵:固定値" else "敵:2d6"

        panelSetup.visibility = View.GONE
        panelPrep.visibility = View.GONE
        panelDeploy.visibility = View.GONE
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
                tvTurnPrompt.text = if (engine.allyFirst) "初期配置（PC先攻）：自由に前線／後方を決定" else "初期配置（PC後攻）：規定数以上を前線に配置"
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
                        tvTurnPrompt.text = if (u != null) "▶ ${u.name} [$wStr / 移動:${u.movedThisTurn.label}]" else "行動する味方を選択"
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
        AlertDialog.Builder(this)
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
        val opts = row.options
        val labels = opts.mapIndexed { idx, opt ->
            val line = if (opt.dialogue.isNotBlank()) "\n  ${opt.dialogue}" else ""
            "行動${idx + 1}: 【${opt.title}】\n  効果: ${opt.summaryText()}（消費:${opt.costNote}）$line"
        }.toTypedArray()

        AlertDialog.Builder(this)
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
                            AlertDialog.Builder(this)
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
                            AlertDialog.Builder(this)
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

}
