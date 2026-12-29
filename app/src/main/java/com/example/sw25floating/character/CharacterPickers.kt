package com.example.sw25floating.character

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterFeat
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort

/**
 * 戦闘特技・練技等・カテゴリ別武器／防具・部位別装飾品・プリセット6枠の検索ピッカー群
 */
object CharacterPickers {

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    private fun featTypeLabel(type: String): String = when (type) {
        "passive" -> "常時"
        "declaration" -> "宣言"
        "main_action" -> "主動作"
        "auto" -> "自動"
        else -> type
    }

    /**
     * カテゴリ絞り込み＆ランク順(B→A→S→SS)→名前順ソート済みの武器選択ピッカー
     */
    fun showCategoryWeaponPicker(
        context: Context,
        category: String,
        candidatesInCategory: List<MasterWeapon>,
        currentName: String,
        onSelected: (MasterWeapon?) -> Unit
    ) {
        val sorted = candidatesInCategory.sortedWith(Sw25EquipSort.weaponComparator)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "〈$category〉内を名前・用法で絞り込み（現在: ${currentName.ifBlank { "未選択" }}）"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val countTv = TextView(context).apply {
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 340)
            )
        }

        fun formatWeaponRow(w: MasterWeapon): String {
            val hitStr = if (w.hit >= 0) "+${w.hit}" else "${w.hit}"
            val dbStr = if (w.db >= 0) "+${w.db}" else "${w.db}"
            val priceStr = w.price?.let { "${it}G" } ?: "-"
            return "[${w.displayRank}ランク] ${w.name} (${w.usage})\n  必筋:${w.reqStr}  命中:$hitStr  威力:k${w.k}@${w.c}  追加D:$dbStr  価格:$priceStr"
        }

        var filtered = sorted
        val displayList = ArrayList<String>(filtered.map { formatWeaponRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter
        countTv.text = "カテゴリ〈$category〉 ${filtered.size} 件（ランク順 B→A→S→SS ／ 名前順）"

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    sorted
                } else {
                    sorted.filter {
                        it.name.lowercase().contains(q) ||
                            it.usage.lowercase().contains(q) ||
                            it.displayRank.lowercase() == q
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { formatWeaponRow(it) })
                adapter.notifyDataSetChanged()
                countTv.text = "カテゴリ〈$category〉 ${filtered.size} 件"
            }
        })

        root.addView(searchInput)
        root.addView(countTv)
        root.addView(listView)

        val dialog = AlertDialog.Builder(context)
            .setTitle("〈$category〉から武器を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            onSelected(picked)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * カテゴリ絞り込み＆ランク順(B→A→S→SS)→名前順ソート済みの防具選択ピッカー
     */
    fun showCategoryArmorPicker(
        context: Context,
        category: String,
        candidatesInCategory: List<MasterArmor>,
        currentName: String,
        onSelected: (MasterArmor?) -> Unit
    ) {
        val sorted = candidatesInCategory.sortedWith(Sw25EquipSort.armorComparator)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "〈$category〉内を名前で絞り込み（現在: ${currentName.ifBlank { "未選択" }}）"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val countTv = TextView(context).apply {
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 340)
            )
        }

        fun formatArmorRow(a: MasterArmor): String {
            val evaStr = if (a.eva >= 0) "+${a.eva}" else "${a.eva}"
            val priceStr = a.price?.let { "${it}G" } ?: "-"
            return "[${a.displayRank}ランク] ${a.name}\n  必筋:${a.reqStr}  防護点:${a.def}  回避:$evaStr  価格:$priceStr"
        }

        var filtered = sorted
        val displayList = ArrayList<String>(filtered.map { formatArmorRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter
        countTv.text = "カテゴリ〈$category〉 ${filtered.size} 件（ランク順 B→A→S→SS ／ 名前順）"

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    sorted
                } else {
                    sorted.filter {
                        it.name.lowercase().contains(q) || it.displayRank.lowercase() == q
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { formatArmorRow(it) })
                adapter.notifyDataSetChanged()
                countTv.text = "カテゴリ〈$category〉 ${filtered.size} 件"
            }
        })

        root.addView(searchInput)
        root.addView(countTv)
        root.addView(listView)

        val dialog = AlertDialog.Builder(context)
            .setTitle("〈$category〉から防具を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            onSelected(picked)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 部位別装飾品ピッカー（頭には頭＋任意のみ、足には足＋任意のみを厳密表示。「他」枠のみ全装飾品切替可）
     */
    fun showSlotAccessoryPicker(
        context: Context,
        slot: String,
        strictSlotCandidates: List<MasterAccessory>,
        allAccessories: List<MasterAccessory>,
        currentName: String,
        onSelected: (MasterAccessory?) -> Unit
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "部位［$slot］の装飾品を名前・効果で検索"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }
        root.addView(searchInput)

        var allowAllInOtherSlot = false
        if (slot == "他") {
            val cbAll = CheckBox(context).apply {
                text = "他部位の装飾品も「他」枠に表示する（SW2.5任意装着ルール）"
                textSize = 10.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            }
            root.addView(cbAll)
            cbAll.setOnCheckedChangeListener { _, checked ->
                allowAllInOtherSlot = checked
                searchInput.text = searchInput.text // 再フィルタ発火
            }
        }

        val countTv = TextView(context).apply {
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4))
        }
        root.addView(countTv)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 330)
            )
        }
        root.addView(listView)

        fun formatAccRow(a: MasterAccessory): String {
            val priceStr = a.price?.let { "${it}G" } ?: "-"
            val descShort = a.description.replace("\n", " ").take(46)
            return "${a.name} [${a.slotPart} / $priceStr]" + if (descShort.isNotBlank()) "\n  $descShort" else ""
        }

        var filtered = strictSlotCandidates
        val displayList = ArrayList<String>(filtered.map { formatAccRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter
        countTv.text = "部位［$slot］装備可能 ${filtered.size} 件（現在: ${currentName.ifBlank { "未装備" }}）"

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val basePool = if (slot == "他" && allowAllInOtherSlot) allAccessories else strictSlotCandidates
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    basePool
                } else {
                    basePool.filter {
                        it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { formatAccRow(it) })
                adapter.notifyDataSetChanged()
                countTv.text = "部位［$slot］候補 ${filtered.size} 件"
            }
        })

        val dialog = AlertDialog.Builder(context)
            .setTitle("部位［$slot］の装飾品を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            onSelected(picked)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 戦闘特技枠ピッカー
     */
    fun showFeatSlotPicker(
        context: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        slotTitle: String,
        currentValue: String,
        onlyDeclaration: Boolean = false,
        onSelected: (String) -> Unit
    ) {
        val allFeats = db.searchFeats("")
            .filter { it.featType != "auto" }
            .filter { !onlyDeclaration || it.featType == "declaration" }

        data class Candidate(val feat: MasterFeat, val unmetReason: String?, val label: String)

        val allCandidates = allFeats.mapNotNull { f ->
            val unmet = Sw25Calc.checkFeatPrerequisiteUnmetReason(f, sheet)
            if (unmet != null && !sheet.showUnmetRequirements) {
                null
            } else {
                val warn = if (unmet != null) " 【要:$unmet】" else ""
                val lbl = "[${featTypeLabel(f.featType)}] ${f.name}$warn\n  ${f.description}"
                Candidate(f, unmet, lbl)
            }
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "特技名・効果で絞り込み（現在: ${currentValue.ifBlank { "未選択" }}）"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val countTv = TextView(context).apply {
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 4))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 340)
            )
        }

        var filtered = allCandidates
        val displayList = ArrayList<String>(filtered.map { it.label })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter
        countTv.text = "候補 ${filtered.size} 件（不足項目表示: ${if (sheet.showUnmetRequirements) "ON" else "OFF"}）"

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    allCandidates
                } else {
                    allCandidates.filter {
                        it.feat.name.lowercase().contains(q) || it.feat.description.lowercase().contains(q)
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { it.label })
                adapter.notifyDataSetChanged()
                countTv.text = "候補 ${filtered.size} 件"
            }
        })

        root.addView(searchInput)
        root.addView(countTv)
        root.addView(listView)

        val dialog = AlertDialog.Builder(context)
            .setTitle("$slotTitle を選択")
            .setView(root)
            .setNeutralButton("自由入力") { _, _ ->
                showFreeTextFeatDialog(context, slotTitle, currentValue, onSelected)
            }
            .setNegativeButton("枠をクリア") { _, _ -> onSelected("") }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position)?.feat ?: return@setOnItemClickListener
            if (picked.name.contains("**") || picked.name.contains("＊＊")) {
                dialog.dismiss()
                showMasteryCategorySubPicker(context, picked.name, onSelected)
            } else {
                onSelected(picked.name)
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showMasteryCategorySubPicker(
        context: Context,
        templateName: String,
        onSelected: (String) -> Unit
    ) {
        val isArmor = templateName.contains("防具")
        val cats = if (isArmor) {
            arrayOf("非金属鎧", "金属鎧", "盾")
        } else {
            Sw25EquipSort.WEAPON_CATEGORIES.toTypedArray()
        }
        AlertDialog.Builder(context)
            .setTitle("$templateName のカテゴリ選択")
            .setItems(cats) { _, which ->
                val replaced = templateName.replace("**", cats[which]).replace("＊＊", cats[which])
                onSelected(replaced)
            }
            .setNegativeButton("そのまま登録") { _, _ -> onSelected(templateName) }
            .show()
    }

    private fun showFreeTextFeatDialog(
        context: Context,
        slotTitle: String,
        currentValue: String,
        onSelected: (String) -> Unit
    ) {
        val input = EditText(context).apply {
            setText(currentValue)
            hint = "例: 《武器習熟A/ソード》"
            setSingleLine(true)
        }
        AlertDialog.Builder(context)
            .setTitle("$slotTitle（自由入力）")
            .setView(input)
            .setPositiveButton("決定") { _, _ ->
                val raw = input.text.toString().trim()
                val formatted = if (raw.isNotEmpty() && !raw.startsWith("《") && !raw.startsWith("△") && !raw.startsWith("●")) {
                    "《$raw》"
                } else {
                    raw
                }
                onSelected(formatted)
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * 練技・呪歌/終律・騎芸・賦術・鼓咆/陣率・相域 枠ピッカー
     */
    fun showArtSlotPicker(
        context: Context,
        db: Sw25Database,
        artCategoryKey: String,
        skillLv: Int,
        showUnmet: Boolean,
        slotLabel: String,
        currentValue: String,
        onSelected: (String) -> Unit
    ) {
        val targetTypes = when (artCategoryKey) {
            "呪歌" -> listOf("呪歌", "終律")
            "鼓咆" -> listOf("鼓咆", "陣率")
            else -> listOf(artCategoryKey)
        }
        val allArts = targetTypes.flatMap { t -> db.searchArts("", t) }

        data class ArtCandidate(val art: MasterArt, val unmet: Boolean, val label: String)

        val candidates = allArts.mapNotNull { a ->
            val reqLv = if (a.artType == "終律" && a.level < 3) 3 else a.level
            val isUnmet = reqLv > skillLv
            if (isUnmet && !showUnmet) {
                null
            } else {
                val warn = if (isUnmet) " 【要Lv$reqLv】" else ""
                ArtCandidate(a, isUnmet, "[${a.artType} Lv.${a.level}] ${a.name}$warn\n  ${a.summary}")
            }
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "${artCategoryKey}名・効果で検索（現在: ${currentValue.ifBlank { "未選択" }}）"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 330)
            ).apply { topMargin = dp(context, 6) }
        }

        var filtered = candidates
        val displayList = ArrayList<String>(filtered.map { it.label })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    candidates
                } else {
                    candidates.filter {
                        it.art.name.lowercase().contains(q) || it.art.summary.lowercase().contains(q)
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { it.label })
                adapter.notifyDataSetChanged()
            }
        })

        root.addView(searchInput)
        root.addView(listView)

        val dialog = AlertDialog.Builder(context)
            .setTitle("$slotLabel を選択")
            .setView(root)
            .setNegativeButton("枠をクリア") { _, _ -> onSelected("") }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position)?.art ?: return@setOnItemClickListener
            val formatted = if (picked.name.startsWith("【")) picked.name else "【${picked.name}】"
            onSelected(formatted)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 武器カードからフロート電卓プリセット6枠の任意の枠へ転送するダイアログ
     */
    fun showPresetTransferDialog(
        context: Context,
        sheet: CharacterSheet,
        weapon: WeaponEntry
    ) {
        val presets = PresetRepository.loadAll(context)
        val activeSlot = PresetRepository.getActiveSlot(context)
        val effK = sheet.calcWeaponEffectiveK(weapon)
        val effC = sheet.calcWeaponEffectiveCrit(weapon)
        val effDb = sheet.calcWeaponDb(weapon)

        val labels = presets.mapIndexed { idx, p ->
            val mark = if (idx == activeSlot) "★選択中 " else ""
            val curInfo = if (!p.isEmpty) "${p.name} (k${p.baseK} @${p.baseCritical} db${p.baseDb})" else "未登録"
            "${mark}枠${idx + 1}: $curInfo"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("転送先プリセット枠を選択 (k$effK @$effC db$effDb)")
            .setItems(labels) { _, which ->
                val presetName = "${sheet.characterName.take(4)}:${weapon.name.ifBlank { "武器" }.take(6)}"
                PresetRepository.saveSlot(
                    context = context,
                    slot = which,
                    name = presetName,
                    baseK = effK,
                    baseCritical = effC,
                    baseDb = effDb
                )
                PresetRepository.setActiveSlot(context, which)
                Toast.makeText(
                    context,
                    "プリセット枠${which + 1}に「$presetName」(k$effK @$effC db$effDb) を保存しました",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
