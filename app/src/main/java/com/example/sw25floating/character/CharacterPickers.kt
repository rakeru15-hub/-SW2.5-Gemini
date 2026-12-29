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
 * 戦闘特技・練技等・購入済み装備限定ピッカー（カテゴリ別武器／防具・部位別装飾品）・プリセット6枠の検索ピッカー群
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
     * 購入済み所持品＋生来武器（パンチ・キック・投げ等）限定、カテゴリ絞り込み＆ランク順(B→A→S→SS)→名前順ソートの武器選択ピッカー
     */
    fun showCategoryWeaponPicker(
        context: Context,
        sheet: CharacterSheet,
        currentWeaponCardIndex: Int,
        category: String,
        candidatesInCategory: List<MasterWeapon>,
        currentName: String,
        onOpenShop: (() -> Unit)? = null,
        onSelected: (MasterWeapon?) -> Unit
    ) {
        val ownedSorted = candidatesInCategory
            .filter { sheet.ownedWeaponQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.weaponComparator)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "所持している〈$category〉武器を絞り込み"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val countTv = TextView(context).apply {
            textSize = 11f
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (ownedSorted.isEmpty()) R.color.accent_amber else R.color.text_secondary
                )
            )
            setPadding(dp(context, 2), dp(context, 6), dp(context, 2), dp(context, 4))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedSorted.isEmpty()) 90 else 320)
            )
        }

        fun sameModeEquippedElsewhereCount(w: MasterWeapon): Int =
            sheet.weapons.withIndex().count { (idx, entry) ->
                idx != currentWeaponCardIndex && entry.name == w.name && entry.usage == w.usage
            }

        fun formatWeaponRow(w: MasterWeapon): String {
            val hitStr = if (w.hit >= 0) "+${w.hit}" else "${w.hit}"
            val dbStr = if (w.db >= 0) "+${w.db}" else "${w.db}"
            val isFree = w.name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES || (w.price != null && w.price == 0)
            val ownedQty = sheet.ownedWeaponQuantity(w)
            val usedElsewhere = sameModeEquippedElsewhereCount(w)
            val stockTag = when {
                isFree -> "生来(購入不要)"
                usedElsewhere >= ownedQty -> "所持:$ownedQty ★他枠で装備中"
                else -> "所持:$ownedQty"
            }
            return "[${w.displayRank}] ${w.name} (${w.usage}) 【$stockTag】\n  必筋:${w.reqStr}  命中:$hitStr  威力:k${w.k}@${w.c}  追加D:$dbStr"
        }

        var filtered = ownedSorted
        val displayList = ArrayList<String>(filtered.map { formatWeaponRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun updateCountHint() {
            countTv.text = if (ownedSorted.isEmpty()) {
                "所持している〈$category〉武器はありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
            } else {
                "所持〈$category〉 ${filtered.size} 件（ランク順 B→A→S→SS ／ 名前順） 現在:${currentName.ifBlank { "未装備" }}"
            }
        }
        updateCountHint()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    ownedSorted
                } else {
                    ownedSorted.filter {
                        it.name.lowercase().contains(q) ||
                            it.usage.lowercase().contains(q) ||
                            it.displayRank.lowercase() == q
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { formatWeaponRow(it) })
                adapter.notifyDataSetChanged()
                updateCountHint()
            }
        })

        root.addView(searchInput)
        root.addView(countTv)
        root.addView(listView)

        val builder = AlertDialog.Builder(context)
            .setTitle("所持〈$category〉から武器を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)

        if (onOpenShop != null) {
            builder.setNeutralButton("🛒 ショップへ") { _, _ -> onOpenShop() }
        }

        val dialog = builder.create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val isFree = picked.name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES || (picked.price != null && picked.price == 0)
            val ownedQty = sheet.ownedWeaponQuantity(picked)
            val usedElsewhere = sameModeEquippedElsewhereCount(picked)
            if (!isFree && usedElsewhere >= ownedQty) {
                Toast.makeText(
                    context,
                    "「${picked.name}(${picked.usage})」の所持数(${ownedQty}本)を超えています。二刀流等で2本装備するにはショップでもう1本購入してください。",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
            onSelected(picked)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 購入済み所持品限定、カテゴリ絞り込み＆ランク順(B→A→S→SS)→名前順ソートの防具・盾選択ピッカー
     */
    fun showCategoryArmorPicker(
        context: Context,
        sheet: CharacterSheet,
        currentArmorIndex: Int,
        category: String,
        candidatesInCategory: List<MasterArmor>,
        currentName: String,
        onOpenShop: (() -> Unit)? = null,
        onSelected: (MasterArmor?) -> Unit
    ) {
        val ownedSorted = candidatesInCategory
            .filter { sheet.ownedArmorQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.armorComparator)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "所持している〈$category〉を絞り込み"
            textSize = 12.5f
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        }

        val countTv = TextView(context).apply {
            textSize = 11f
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (ownedSorted.isEmpty()) R.color.accent_amber else R.color.text_secondary
                )
            )
            setPadding(dp(context, 2), dp(context, 6), dp(context, 2), dp(context, 4))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedSorted.isEmpty()) 90 else 320)
            )
        }

        fun equippedElsewhereCount(a: MasterArmor): Int =
            sheet.armors.withIndex().count { (idx, entry) ->
                idx != currentArmorIndex && entry.name == a.name
            }

        fun formatArmorRow(a: MasterArmor): String {
            val evaStr = if (a.eva >= 0) "+${a.eva}" else "${a.eva}"
            val ownedQty = sheet.ownedArmorQuantity(a)
            val usedElsewhere = equippedElsewhereCount(a)
            val stockTag = if (usedElsewhere >= ownedQty) "所持:$ownedQty ★他枠で登録中" else "所持:$ownedQty"
            return "[${a.displayRank}] ${a.name} 【$stockTag】\n  必筋:${a.reqStr}  防護点:${a.def}  回避:$evaStr"
        }

        var filtered = ownedSorted
        val displayList = ArrayList<String>(filtered.map { formatArmorRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun updateCountHint() {
            countTv.text = if (ownedSorted.isEmpty()) {
                "所持している〈$category〉はありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
            } else {
                "所持〈$category〉 ${filtered.size} 件（ランク順 B→A→S→SS ／ 名前順） 現在:${currentName.ifBlank { "未装備" }}"
            }
        }
        updateCountHint()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    ownedSorted
                } else {
                    ownedSorted.filter {
                        it.name.lowercase().contains(q) || it.displayRank.lowercase() == q
                    }
                }
                displayList.clear()
                displayList.addAll(filtered.map { formatArmorRow(it) })
                adapter.notifyDataSetChanged()
                updateCountHint()
            }
        })

        root.addView(searchInput)
        root.addView(countTv)
        root.addView(listView)

        val builder = AlertDialog.Builder(context)
            .setTitle("所持〈$category〉から防具を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)

        if (onOpenShop != null) {
            builder.setNeutralButton("🛒 ショップへ") { _, _ -> onOpenShop() }
        }

        val dialog = builder.create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val ownedQty = sheet.ownedArmorQuantity(picked)
            val usedElsewhere = equippedElsewhereCount(picked)
            if (usedElsewhere >= ownedQty) {
                Toast.makeText(
                    context,
                    "「${picked.name}」は既に他の防具枠に設定されています（所持数:${ownedQty}）",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnItemClickListener
            }
            onSelected(picked)
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 購入済み所持品限定・部位別装飾品ピッカー（頭には頭＋任意のみ、足には足＋任意のみ。「他」枠のみ全所持装飾品トグル可）
     */
    fun showSlotAccessoryPicker(
        context: Context,
        sheet: CharacterSheet,
        currentAccessoryIndex: Int,
        slot: String,
        strictSlotCandidates: List<MasterAccessory>,
        allAccessories: List<MasterAccessory>,
        currentName: String,
        onOpenShop: (() -> Unit)? = null,
        onSelected: (MasterAccessory?) -> Unit
    ) {
        val ownedStrict = strictSlotCandidates.filter { sheet.ownedAccessoryQuantity(it) > 0 }
        val ownedAll = allAccessories.filter { sheet.ownedAccessoryQuantity(it) > 0 }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 4))
        }

        val searchInput = EditText(context).apply {
            hint = "所持している部位［$slot］装飾品を検索"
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
                text = "所持している他部位の装飾品も「他」枠に表示（SW2.5任意装着ルール）"
                textSize = 10.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            }
            root.addView(cbAll)
            cbAll.setOnCheckedChangeListener { _, checked ->
                allowAllInOtherSlot = checked
                searchInput.text = searchInput.text
            }
        }

        val countTv = TextView(context).apply {
            textSize = 11f
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (ownedStrict.isEmpty()) R.color.accent_amber else R.color.text_secondary
                )
            )
            setPadding(dp(context, 2), dp(context, 6), dp(context, 2), dp(context, 4))
        }
        root.addView(countTv)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedStrict.isEmpty() && slot != "他") 90 else 310)
            )
        }
        root.addView(listView)

        fun equippedElsewhereCount(a: MasterAccessory): Int =
            sheet.accessories.withIndex().count { (idx, entry) ->
                idx != currentAccessoryIndex && entry.name == a.name
            }

        fun formatAccRow(a: MasterAccessory): String {
            val ownedQty = sheet.ownedAccessoryQuantity(a)
            val usedElsewhere = equippedElsewhereCount(a)
            val stockTag = if (usedElsewhere >= ownedQty) "所持:$ownedQty ★他部位で装備中" else "所持:$ownedQty"
            val descShort = a.description.replace("\n", " ").take(46)
            return "${a.name} [${a.slotPart} / $stockTag]" + if (descShort.isNotBlank()) "\n  $descShort" else ""
        }

        var filtered = ownedStrict
        val displayList = ArrayList<String>(filtered.map { formatAccRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun updateCountHint() {
            countTv.text = if (filtered.isEmpty()) {
                "装備可能な部位［$slot］の所持装飾品がありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
            } else {
                "部位［$slot］所持候補 ${filtered.size} 件（現在: ${currentName.ifBlank { "未装備" }}）"
            }
        }
        updateCountHint()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val basePool = if (slot == "他" && allowAllInOtherSlot) ownedAll else ownedStrict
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
                updateCountHint()
            }
        })

        val builder = AlertDialog.Builder(context)
            .setTitle("所持品から部位［$slot］の装飾品を選択")
            .setView(root)
            .setNegativeButton("未装備(クリア)") { _, _ -> onSelected(null) }
            .setPositiveButton("閉じる", null)

        if (onOpenShop != null) {
            builder.setNeutralButton("🛒 ショップへ") { _, _ -> onOpenShop() }
        }

        val dialog = builder.create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val picked = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val ownedQty = sheet.ownedAccessoryQuantity(picked)
            val usedElsewhere = equippedElsewhereCount(picked)
            if (usedElsewhere >= ownedQty) {
                Toast.makeText(
                    context,
                    "「${picked.name}」の所持数(${ownedQty}個)を超えています。複数部位に同時装備するにはショップでもう1個購入してください。",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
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
     * 武器カードからフロート電卓プリセット6枠の任意の枠へ連動転送するダイアログ
     */
    fun showPresetTransferDialog(
        context: Context,
        sheet: CharacterSheet,
        weapon: WeaponEntry,
        weaponIndex: Int = 0
    ) {
        val presets = PresetRepository.loadAll(context)
        val activeSlot = PresetRepository.getActiveSlot(context)
        val effHit = sheet.calcWeaponHit(weapon)
        val effK = sheet.calcWeaponEffectiveK(weapon)
        val effC = sheet.calcWeaponEffectiveCrit(weapon)
        val effDb = sheet.calcWeaponDb(weapon)

        val labels = presets.mapIndexed { idx, p ->
            val mark = if (idx == activeSlot) "★選択中 " else ""
            val curInfo = if (!p.isEmpty) "${p.displayTitle()} (k${p.effectiveK()} @${p.effectiveCritical()} db${p.effectiveDb()})" else "未登録"
            "${mark}枠${idx + 1}: $curInfo"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("連動登録する枠を選択 (命中+$effHit / k$effK @$effC db$effDb)")
            .setItems(labels) { _, which ->
                PresetRepository.assignWeaponToSlot(
                    context = context,
                    slot = which,
                    sheet = sheet,
                    weapon = weapon,
                    weaponIndex = weaponIndex
                )
                Toast.makeText(
                    context,
                    "枠${which + 1}に「${weapon.name.ifBlank { "武器" }}」をキャラ連動で登録しました",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
