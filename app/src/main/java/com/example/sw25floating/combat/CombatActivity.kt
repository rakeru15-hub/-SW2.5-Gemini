package com.example.sw25floating.combat

import android.os.Bundle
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
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterMagic
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.MasterMonsterPart
import com.example.sw25floating.data.MasterMonsterSpoil
import com.example.sw25floating.data.Sw25Database
import kotlin.math.abs
import org.json.JSONObject

class CombatActivity : AppCompatActivity() {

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
        engine = BasicCombatEngine(RatingCalculator(this), db = db)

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
        val savedPcs = CharacterRepository.loadAll(this)
        if (savedPcs.isNotEmpty()) {
            savedPcs.take(4).forEach { engine.addAllyFromSheet(it) }
        } else {
            engine.addSamplePartyIfEmpty()
        }
        engine.log("編成フェイズ：味方PCと敵魔物を追加して「戦闘開始」を押してください。")
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btn_combat_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_combat_inspect).setOnClickListener { showBattleInspectDialog() }

        btnToggleFixed.setOnClickListener {
            engine.useMonsterFixedValue = !engine.useMonsterFixedValue
            refreshUi()
        }

        findViewById<Button>(R.id.btn_add_ally).setOnClickListener { showAddAllyDialog() }
        findViewById<Button>(R.id.btn_add_enemy).setOnClickListener { showAddEnemyDialog() }
        findViewById<Button>(R.id.btn_clear_roster).setOnClickListener {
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

        findViewById<Button>(R.id.btn_new_battle).setOnClickListener {
            engine.units.clear()
            engine.logs.clear()
            engine.phase = CombatPhase.SETUP
            initDefaultRoster()
            refreshUi()
        }
    }

    // =========================================================================
    // 編成ダイアログ（味方PC・敵魔物DB追加）
    // =========================================================================
    private fun showAddAllyDialog() {
        val saved = CharacterRepository.loadAll(this)
        if (saved.isEmpty()) {
            engine.addSamplePartyIfEmpty()
            Toast.makeText(this, "保存キャラがないためサンプルパーティを追加しました", Toast.LENGTH_SHORT).show()
            refreshUi()
            return
        }
        val names = saved.map { s ->
            val skSummary = CharacterSheetSkillsPreview(s)
            "${s.characterName} (Lv.${s.adventurerLevel()} ${s.race}) $skSummary"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("味方PCを追加")
            .setItems(names) { _, which ->
                val added = engine.addAllyFromSheet(saved[which])
                engine.log("味方追加: ${added.name}（特技:${added.learnedFeats.size} / 練技:${added.learnedEnhancerArts.size}）")
                refreshUi()
            }.show()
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
                u.area = if (u.area == BasicArea.FRONTLINE) BasicArea.ALLY_BACK else BasicArea.FRONTLINE
                refreshUi()
            }.show()
    }

    private fun showSwitchAllyDialog() {
        val avail = engine.activeAllies().filter { !it.hasActed }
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
        val enemies = engine.activeEnemies()
        if (enemies.isEmpty()) return

        // 複数武器または【ファイアブレス】待機中なら攻撃手段を選択可能にする
        val hasFireBreath = u.effects.any { it.sourceKey == "art:ファイアブレス" }
        if ((u.weaponOptions.size >= 2 || hasFireBreath) && !afterMultiActionMagic) {
            val weaponLabels = u.weaponOptions.mapIndexed { idx, w ->
                val sel = if (idx == u.selectedWeaponIndex) "★" else "・"
                val bulletNote = if (w.attackKind == "gun" && u.loadedBullet != null) " [装填:${u.loadedBullet!!.magicName}]" else ""
                "$sel ${w.name}(${w.usage}) 命+${w.hitBase} k${w.k}@${w.crit} D+${w.db}$bulletNote"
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

        val titleBullet = if (bullet != null) "【${bullet.magicName}】" else "k${w.k}@${w.crit}"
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

    // =========================================================================
    // 魔法コマンド（習得している魔法系統・レベル・信仰神の特殊神聖・妖精契約ランクを厳密反映）
    // =========================================================================
    private fun showMagicDialog(fromMultiAction: Boolean = false, isPrep: Boolean = false) {
        val u = engine.activeUnit() ?: return
        val usableAll = engine.getUsableMagicsForUnit(u, query = "", onlyPrep = isPrep)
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

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 16, 40, 8)
        }
        val et = EditText(this).apply { hint = "魔法名・効果・系統で絞り込み（空欄で習得魔法一覧）" }
        box.addView(et)

        // フェアリーテイマーLv3以上なら妖精契約パターン（4系統/3系統/全系統：メイガスアーツ p.128）をワンタップ切替可能
        if (u.skillLv("lvFai") >= 3) {
            val modes = listOf("4系統", "3系統", "全系統")
            val btnContract = Button(this).apply {
                val (eR, sR) = engine.fairyContractMaxRanks(u.skillLv("lvFai"), u.fairyContractMode)
                text = "妖精契約: ${u.fairyContractMode}（属性${eR}ランク${if (sR > 0) " / 特殊${sR}ランク" else ""}）タップで切替"
                textSize = 11f
                setOnClickListener {
                    val nextIdx = (modes.indexOf(u.fairyContractMode) + 1) % modes.size
                    u.fairyContractMode = modes[nextIdx]
                    val (ne, ns) = engine.fairyContractMaxRanks(u.skillLv("lvFai"), u.fairyContractMode)
                    text = "妖精契約: ${u.fairyContractMode}（属性${ne}ランク${if (ns > 0) " / 特殊${ns}ランク" else ""}）タップで切替"
                }
            }
            box.addView(btnContract)
        }

        val crystalInfo = if (u.manaCrystals.isNotEmpty()) " + 魔晶石(${u.manaCrystals.joinToString("+")}点)" else ""
        AlertDialog.Builder(this)
            .setTitle("${u.name} の魔法（残MP:${u.primaryPart().currentMp}$crystalInfo）")
            .setView(box)
            .setPositiveButton("一覧表示") { _, _ ->
                val q = et.text.toString().trim()
                val magics = engine.getUsableMagicsForUnit(u, query = q, onlyPrep = isPrep)
                if (magics.isEmpty()) {
                    Toast.makeText(this, "条件に一致する習得魔法がありません", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val shown = magics.take(60)
                val mLabels = shown.map { m ->
                    val sk = engine.magicSkillKeyFor(m)
                    val pwr = engine.magicPowerForSkill(u, sk)
                    val mp = engine.calcAdjustedMpCost(u, m.mpCost ?: 0, sk)
                    val auxTag = if (m.isAuxiliaryMagic) "[▶▶補助] " else ""
                    val formulaBadge = engine.describeMagicFormulaBadge(m, u).let { if (it.isNotEmpty()) " $it" else "" }
                    "$auxTag[${m.skillCategory} Lv.${m.level}] ${m.name} (MP$mp / 魔力$pwr)$formulaBadge\n  ${m.summary}"
                }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("行使する魔法を選択（習得済み ${magics.size}種）")
                    .setItems(mLabels) { _, mIdx ->
                        val magic = shown[mIdx]
                        promptMagicTargetAndCast(u, magic, isPrep = isPrep)
                    }
                    .setNegativeButton("戻る", null)
                    .show()
            }
            .setNegativeButton("キャンセル") { _, _ ->
                if (fromMultiAction) {
                    engine.consumeMainAction(u)
                    if (u.hasActed) engine.finishCurrentUnitTurn()
                    refreshUi()
                }
            }
            .show()
    }

    private fun promptMagicTargetAndCast(caster: CombatUnit, magic: MasterMagic, isPrep: Boolean) {
        // 術者自身・弾丸装填は対象選択不要で即時発動！
        if (magic.target.contains("弾丸") || magic.target == "術者" || magic.rangeShape.startsWith("術者")) {
            val res = engine.castMagic(caster, magic, caster, isPrep = isPrep)
            if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
            else if (!isPrep && caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
            refreshUi()
            return
        }

        val wantAllies = magic.summary.contains("回復") || magic.resistance == "任意" || magic.name == "アウェイクン"
        val candidates = if (wantAllies) engine.allies() else engine.activeEnemies()
        if (candidates.isEmpty()) return

        val canExpandCount = !isPrep && !magic.isAuxiliaryMagic &&
            !magic.target.contains("エリア") && !magic.target.contains("すべて") &&
            (caster.hasFeat("魔法拡大/数") || caster.hasFeat("魔法拡大／数") || caster.hasFeat("魔法拡大すべて")) &&
            candidates.size >= 2

        if (canExpandCount) {
            val checked = BooleanArray(candidates.size) { it == 0 }
            val names = candidates.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("【${magic.name}】対象選択（《魔法拡大/数》複数選択可）")
                .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton("行使") { _, _ ->
                    val picked = candidates.filterIndexed { idx, _ -> checked[idx] }
                    if (picked.isEmpty()) return@setPositiveButton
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
            AlertDialog.Builder(this)
                .setTitle("【${magic.name}】の対象を選択")
                .setItems(candidates.map { "${it.name} [${it.area.label}] ${it.hpSummary()}" }.toTypedArray()) { _, tIdx ->
                    val res = engine.castMagic(caster, magic, candidates[tIdx], isPrep = isPrep)
                    if (res !in listOf("OK", "FUMBLE")) Toast.makeText(this, res, Toast.LENGTH_LONG).show()
                    else if (!isPrep && caster.hasActed && engine.phase != CombatPhase.FINISHED) engine.finishCurrentUnitTurn()
                    refreshUi()
                }.show()
        }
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
                tvTurnPrompt.text = "戦闘終了：ログの戦利品を確認してください"
            }
        }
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
}
