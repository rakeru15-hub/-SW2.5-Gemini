package com.example.sw25floating

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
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
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.StatModifier
import com.example.sw25floating.data.Sw25Database

class MainActivity : AppCompatActivity() {

    private lateinit var db: Sw25Database
    private lateinit var calculator: RatingCalculator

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
                Toast.makeText(this, "先にキャラクターを作成してください", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, CharacterActivity::class.java))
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
                    PresetRepository.notifyPresetsChanged(this)
                } else {
                    // 空き枠をタップしたときも連動キャラがいれば直ちに装備割当ダイアログを案内可能
                    PresetRepository.notifyPresetsChanged(this)
                }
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

        findViewById<Button>(R.id.btn_open_characters).setOnClickListener {
            startActivity(Intent(this, CharacterActivity::class.java))
        }
        findViewById<Button>(R.id.btn_open_shop).setOnClickListener {
            val linkedId = currentLinkedSheet()?.id ?: ""
            startActivity(Intent(this, ShopActivity::class.java).putExtra(ShopActivity.EXTRA_CHAR_ID, linkedId))
        }
        findViewById<Button>(R.id.btn_open_combat).setOnClickListener {
            startActivity(Intent(this, CombatActivity::class.java))
        }
        findViewById<Button>(R.id.btn_manage_packs).setOnClickListener {
            showDataPackDialog()
        }
        btnCalc.setOnClickListener { runCalculation() }

        reloadCharactersAndPresets()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        reloadCharactersAndPresets()
    }

    private fun currentLinkedSheet(): CharacterSheet? {
        val linkedId = PresetRepository.getLinkedCharacterId(this)
        return savedCharacters.firstOrNull { it.id == linkedId } ?: savedCharacters.firstOrNull()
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
                    "${c.characterName}（Lv.${c.adventurerLevel()} / ${c.race}）"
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

    /**
     * 連動キャラクターの武器・習得済み威力魔法から選択中の枠へ割り当てるダイアログ
     */
    private fun showAssignFromCharacterDialog() {
        val sheet = currentLinkedSheet()
        if (sheet == null) {
            AlertDialog.Builder(this)
                .setTitle("連動キャラクターが未作成です")
                .setMessage("キャラクター作成画面でPCを作成・保存すると、装備武器や攻撃魔法がプリセットと自動連動します。テスト計算欄の数値を手動登録することもできます。")
                .setPositiveButton("キャラ作成画面を開く") { _, _ ->
                    startActivity(Intent(this, CharacterActivity::class.java))
                }
                .setNeutralButton("手動数値を登録") { _, _ ->
                    saveManualTestValuesToActiveSlot()
                }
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
                    startActivity(Intent(this, CharacterActivity::class.java))
                }
                .setNeutralButton("手動数値を登録") { _, _ ->
                    saveManualTestValuesToActiveSlot()
                }
                .setNegativeButton("キャンセル", null)
                .show()
            return
        }

        val labels = options.map { it.detailLabel }.toTypedArray()
        AlertDialog.Builder(this)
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
            .setNeutralButton("手動数値(下欄)で登録") { _, _ ->
                saveManualTestValuesToActiveSlot()
            }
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
                    AlertDialog.Builder(this)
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
        } else {
            tvPermissionStatus.text = "他のアプリの上に表示：未許可"
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
            btnOverlayPermission.text = "オーバーレイ権限を許可する"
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
}
