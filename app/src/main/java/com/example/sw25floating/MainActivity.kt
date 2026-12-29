package com.example.sw25floating

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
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
import com.example.sw25floating.combat.CombatActivity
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

    private lateinit var tvSelectedPreset: TextView
    private lateinit var presetButtons: List<Button>
    private lateinit var btnPresetSave: Button
    private lateinit var btnPresetBuff: Button
    private lateinit var btnPresetRename: Button
    private lateinit var btnPresetDelete: Button

    private var presets: List<CalcPreset> = emptyList()
    private var activeSlot: Int = 0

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
                        Toast.makeText(
                            this,
                            "パック「${summary.packId}」を導入しました（武器:${summary.weaponsAdded} / 防具:${summary.armorsAdded} / 魔物:${summary.monstersAdded}）",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "パック読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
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

        reloadPresets()

        presetButtons.forEachIndexed { index, button ->
            button.setOnClickListener {
                activeSlot = index
                PresetRepository.setActiveSlot(this, index)
                val preset = presets[index]
                if (!preset.isEmpty) {
                    etRating.setText(preset.effectiveK().toString())
                    etCrit.setText(preset.effectiveCritical().toString())
                    etDb.setText(preset.effectiveDb().toString())
                    saveInputs()
                    Toast.makeText(this, "「${preset.displayTitle()}」を読込", Toast.LENGTH_SHORT).show()
                }
                refreshPresetUi()
            }
        }

        btnPresetSave.setOnClickListener { saveCurrentToActiveSlot() }
        btnPresetBuff.setOnClickListener { showPresetBuffDialog() }
        btnPresetRename.setOnClickListener { showRenameDialog(activeSlot) }
        btnPresetDelete.setOnClickListener {
            val target = presets[activeSlot]
            if (target.isEmpty) {
                Toast.makeText(this, "この枠はすでに空です", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AlertDialog.Builder(this)
                .setTitle("プリセット削除")
                .setMessage("「${target.displayTitle()}」を初期化しますか？")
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
        findViewById<Button>(R.id.btn_open_combat).setOnClickListener {
            startActivity(Intent(this, CombatActivity::class.java))
        }
        findViewById<Button>(R.id.btn_manage_packs).setOnClickListener {
            showDataPackDialog()
        }
        btnCalc.setOnClickListener { runCalculation() }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        reloadPresets()
    }

    private fun reloadPresets() {
        presets = PresetRepository.loadAll(this)
        activeSlot = PresetRepository.getActiveSlot(this)
        refreshPresetUi()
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
        tvSelectedPreset.text = if (current == null || current.isEmpty) {
            "選択中: 枠${activeSlot + 1}（未保存）"
        } else {
            val buffs = current.modifiers.filter { it.enabled }.joinToString(",") { it.name }
            val buffText = if (buffs.isBlank()) "" else " [$buffs]"
            "選択中: ${current.displayTitle()}  [k${current.effectiveK()} @${current.effectiveCritical()} db${current.effectiveDb()}]$buffText"
        }
    }

    private fun saveCurrentToActiveSlot() {
        val k = etRating.text.toString().toIntOrNull()
        val c = etCrit.text.toString().toIntOrNull()
        val dbVal = etDb.text.toString().toIntOrNull()
        if (k == null || c == null || dbVal == null) {
            Toast.makeText(this, "数値を正しく入力してください", Toast.LENGTH_SHORT).show()
            return
        }
        val existing = presets[activeSlot]
        presets = PresetRepository.saveSlot(
            context = this,
            slot = activeSlot,
            name = existing.displayTitle(),
            baseK = k,
            baseCritical = c,
            baseDb = dbVal,
            modifiers = existing.modifiers
        )
        saveInputs()
        refreshPresetUi()
        Toast.makeText(this, "枠${activeSlot + 1}に保存しました", Toast.LENGTH_SHORT).show()
    }

    private fun showPresetBuffDialog() {
        val current = presets[activeSlot]
        val candidates = listOf(
            StatModifier("全力攻撃Ⅰ (db+4)", "db", 4),
            StatModifier("全力攻撃Ⅱ (db+12)", "db", 12),
            StatModifier("必殺攻撃 (C-1)", "crit", -1),
            StatModifier("マッスルベアー (db+2)", "db", 2),
            StatModifier("エンチャントウェポン (db+1)", "db", 1),
            StatModifier("クリティカルレイ (C-1)", "crit", -1)
        )
        val checked = candidates.map { cand ->
            current.modifiers.any { it.name == cand.name && it.enabled }
        }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("枠${activeSlot + 1}のバフ補正を選択")
            .setMultiChoiceItems(candidates.map { it.name }.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("適用") { _, _ ->
                val activeMods = candidates.filterIndexed { i, _ -> checked[i] }
                presets = PresetRepository.saveSlot(
                    context = this,
                    slot = activeSlot,
                    name = current.displayTitle(),
                    baseK = current.baseK,
                    baseCritical = current.baseCritical,
                    baseDb = current.baseDb,
                    modifiers = activeMods
                )
                val updated = presets[activeSlot]
                etRating.setText(updated.effectiveK().toString())
                etCrit.setText(updated.effectiveCritical().toString())
                etDb.setText(updated.effectiveDb().toString())
                saveInputs()
                refreshPresetUi()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showRenameDialog(slot: Int) {
        val current = presets[slot]
        val input = EditText(this).apply {
            setText(if (current.isEmpty) "" else current.name)
            hint = "例: ロングソード / ファイアボール"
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
            val tag = if (it.isMaster) "[標準]" else "[追加]"
            "$tag ${it.name} v${it.version} (${it.packId})"
        }
        val msg = if (lines.isEmpty()) "パックなし" else lines.joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("導入済みデータパック (${packs.size}件)")
            .setMessage(msg)
            .setPositiveButton("JSONパックを追加") { _, _ ->
                importPackLauncher.launch(arrayOf("application/json", "text/*"))
            }
            .setNeutralButton("追加パック削除") { _, _ ->
                val custom = packs.filter { !it.isMaster }
                if (custom.isEmpty()) {
                    Toast.makeText(this, "削除可能な追加パックがありません", Toast.LENGTH_SHORT).show()
                    return@setNeutralButton
                }
                AlertDialog.Builder(this)
                    .setTitle("削除するパックを選択")
                    .setItems(custom.map { "${it.name} (${it.packId})" }.toTypedArray()) { _, idx ->
                        DataPackImporter.deletePack(db, custom[idx].packId)
                        Toast.makeText(this, "「${custom[idx].name}」を削除しました", Toast.LENGTH_SHORT).show()
                    }.show()
            }
            .setNegativeButton("閉じる", null)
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
            tvDetail.text = "内訳: ${result.formatDetailLine()}"
        } catch (e: IllegalArgumentException) {
            tvResult.text = e.message ?: "入力値エラー"
            tvDetail.text = ""
        }
    }
}
