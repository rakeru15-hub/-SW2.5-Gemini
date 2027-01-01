package com.example.sw25floating.character

import com.example.sw25floating.ui.StyledChoiceDialog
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
 * 戦闘特技・練技等・購入済み＆装備ルール適合限定ピッカー（カテゴリ別武器／防具・部位別装飾品）・プリセット6枠ピッカー群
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
     * 購入済み所持品＋生来武器（パンチ・キック・投げ・牙・尻尾等）の中から、
     * キャラクターの特技（カテゴリ別武器習熟A/S・武器の達人・特殊楽器習熟）、習得技能、必要筋力（フェンサー半分等）、
     * 身体的特徴（牙・尻尾）、盾との両手排他ルールを満たす武器のみを装備可能とするピッカー
     */
    fun showCategoryWeaponPicker(
        context: Context,
        sheet: CharacterSheet,
        currentWeaponCardIndex: Int,
        category: String,
        candidatesInCategory: List<MasterWeapon>,
        currentName: String,
        preferredSkillKey: String = "",
        onOpenShop: (() -> Unit)? = null,
        onSelected: (MasterWeapon?) -> Unit
    ) {
        data class EvaluatedWeapon(
            val weapon: MasterWeapon,
            val eval: Sw25EquipRules.WeaponCheckResult
        )

        val ownedEvaluated = candidatesInCategory
            .filter { sheet.ownedWeaponQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.weaponComparator)
            .map { w ->
                EvaluatedWeapon(
                    weapon = w,
                    eval = Sw25EquipRules.evaluateWeaponEligibility(
                        sheet = sheet,
                        mw = w,
                        weaponSlotIndex = currentWeaponCardIndex,
                        preferredSkillKey = preferredSkillKey
                    )
                )
            }

        val eligibleOnly = ownedEvaluated.filter { it.eval.canEquip }
        val ineligibleCount = ownedEvaluated.size - eligibleOnly.size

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
        root.addView(searchInput)

        var showIneligible = eligibleOnly.isEmpty() && ineligibleCount > 0
        var cbShowBlockedRef: CheckBox? = null
        if (ineligibleCount > 0) {
            val cbShowBlocked = CheckBox(context).apply {
                text = "条件不足で装備できない所持品も理由付きで確認 ($ineligibleCount 件)"
                textSize = 10.5f
                isChecked = showIneligible
                setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
            }
            root.addView(cbShowBlocked)
            cbShowBlockedRef = cbShowBlocked
        }

        val countTv = TextView(context).apply {
            textSize = 11f
            setPadding(dp(context, 2), dp(context, 5), dp(context, 2), dp(context, 4))
        }
        root.addView(countTv)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedEvaluated.isEmpty()) 90 else 320)
            )
        }
        root.addView(listView)

        fun sameModeEquippedElsewhereCount(w: MasterWeapon): Int =
            sheet.weapons.withIndex().count { (idx, entry) ->
                idx != currentWeaponCardIndex && entry.name == w.name && entry.usage == w.usage
            }

        fun formatWeaponRow(ew: EvaluatedWeapon): String {
            val w = ew.weapon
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
            return if (ew.eval.canEquip) {
                val skName = CharacterSheet.SKILL_DEF_MAP[ew.eval.recommendedSkillKey]?.name ?: ""
                val skHint = if (skName.isNotEmpty()) " / $skName" else ""
                "[${w.displayRank}] ${w.name} (${w.usage}) 【$stockTag$skHint】\n  必筋:${w.reqStr}  命中:$hitStr  威力:k${w.k}@${w.c}  追加D:$dbStr"
            } else {
                "⛔ [${w.displayRank}] ${w.name} (${w.usage}) 【装備不可】\n  理由: ${ew.eval.reason} （必筋:${w.reqStr}）"
            }
        }

        fun currentPool(): List<EvaluatedWeapon> =
            if (showIneligible) ownedEvaluated else eligibleOnly

        var filtered = currentPool()
        val displayList = ArrayList<String>(filtered.map { formatWeaponRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun updateCountHint() {
            when {
                ownedEvaluated.isEmpty() -> {
                    countTv.text = "所持している〈$category〉武器はありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
                }
                eligibleOnly.isEmpty() -> {
                    countTv.text = "所持〈$category〉のうち現在装備可能な武器は 0 件です（特技・技能・必筋・特徴不足: $ineligibleCount 件）"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
                }
                else -> {
                    val blockedNote = if (ineligibleCount > 0) " ／ 条件不足:${ineligibleCount}件" else ""
                    countTv.text = "装備可能〈$category〉 ${eligibleOnly.size} 件$blockedNote（ランク順 B→A→S→SS）"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                }
            }
        }
        updateCountHint()

        fun refreshWeaponFilter() {
            val base = currentPool()
            val q = searchInput.text?.toString()?.trim()?.lowercase() ?: ""
            filtered = if (q.isEmpty()) {
                base
            } else {
                base.filter {
                    it.weapon.name.lowercase().contains(q) ||
                        it.weapon.usage.lowercase().contains(q) ||
                        it.weapon.displayRank.lowercase() == q
                }
            }
            displayList.clear()
            displayList.addAll(filtered.map { formatWeaponRow(it) })
            adapter.notifyDataSetChanged()
            updateCountHint()
        }

        cbShowBlockedRef?.setOnCheckedChangeListener { _, checked ->
            showIneligible = checked
            refreshWeaponFilter()
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refreshWeaponFilter()
            }
        })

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
            val pickedEval = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val picked = pickedEval.weapon
            if (!pickedEval.eval.canEquip) {
                Toast.makeText(
                    context,
                    "「${picked.name}」は装備できません: ${pickedEval.eval.reason}",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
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
     * 購入済み所持品の中から、カテゴリ別《防具習熟A/S》《防具の達人》、
     * グラップラー／バトルダンサー防具・盾制限、フェンサー必要筋力半分制限、2H武器×盾排他ルールを満たす防具のみ装備可能とするピッカー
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
        data class EvaluatedArmor(
            val armor: MasterArmor,
            val blockReason: String?,
            val magicPenaltyNote: String?
        )

        val ownedEvaluated = candidatesInCategory
            .filter { sheet.ownedArmorQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.armorComparator)
            .map { a ->
                val reason = Sw25EquipRules.checkArmorEligibility(sheet, a)
                val tempEntry = ArmorEntry(
                    name = a.name,
                    category = a.displayCategory,
                    reqStr = a.reqStr,
                    evaMod = a.eva,
                    defPoint = a.def
                )
                val magNote = Sw25EquipRules.calcArmorMagicPenaltyNote(sheet, listOf(tempEntry))
                EvaluatedArmor(a, reason, magNote)
            }

        val eligibleOnly = ownedEvaluated.filter { it.blockReason == null }
        val ineligibleCount = ownedEvaluated.size - eligibleOnly.size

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
        root.addView(searchInput)

        var showIneligible = eligibleOnly.isEmpty() && ineligibleCount > 0
        var cbShowBlockedArmorRef: CheckBox? = null
        if (ineligibleCount > 0) {
            val cbShowBlocked = CheckBox(context).apply {
                text = "条件不足で装備できない所持防具も理由付きで確認 ($ineligibleCount 件)"
                textSize = 10.5f
                isChecked = showIneligible
                setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
            }
            root.addView(cbShowBlocked)
            cbShowBlockedArmorRef = cbShowBlocked
        }

        val countTv = TextView(context).apply {
            textSize = 11f
            setPadding(dp(context, 2), dp(context, 5), dp(context, 2), dp(context, 4))
        }
        root.addView(countTv)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedEvaluated.isEmpty()) 90 else 320)
            )
        }
        root.addView(listView)

        fun equippedElsewhereCount(a: MasterArmor): Int =
            sheet.armors.withIndex().count { (idx, entry) ->
                idx != currentArmorIndex && entry.name == a.name
            }

        fun formatArmorRow(ea: EvaluatedArmor): String {
            val a = ea.armor
            val evaStr = if (a.eva >= 0) "+${a.eva}" else "${a.eva}"
            val ownedQty = sheet.ownedArmorQuantity(a)
            val usedElsewhere = equippedElsewhereCount(a)
            val stockTag = if (usedElsewhere >= ownedQty) "所持:$ownedQty ★他枠で登録中" else "所持:$ownedQty"
            return if (ea.blockReason == null) {
                val magWarn = if (ea.magicPenaltyNote != null) "\n  ⚠${ea.magicPenaltyNote}" else ""
                "[${a.displayRank}] ${a.name} 【$stockTag】\n  必筋:${a.reqStr}  防護点:${a.def}  回避:$evaStr$magWarn"
            } else {
                "⛔ [${a.displayRank}] ${a.name} 【装備不可】\n  理由: ${ea.blockReason} （必筋:${a.reqStr}）"
            }
        }

        fun currentPool(): List<EvaluatedArmor> =
            if (showIneligible) ownedEvaluated else eligibleOnly

        var filtered = currentPool()
        val displayList = ArrayList<String>(filtered.map { formatArmorRow(it) })
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun updateCountHint() {
            when {
                ownedEvaluated.isEmpty() -> {
                    countTv.text = "所持している〈$category〉はありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
                }
                eligibleOnly.isEmpty() -> {
                    countTv.text = "所持〈$category〉のうち現在装備可能な防具は 0 件です（習熟・技能・必筋・両手制限: $ineligibleCount 件）"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
                }
                else -> {
                    val blockedNote = if (ineligibleCount > 0) " ／ 条件不足:${ineligibleCount}件" else ""
                    countTv.text = "装備可能〈$category〉 ${eligibleOnly.size} 件$blockedNote（ランク順 B→A→S→SS）"
                    countTv.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                }
            }
        }
        updateCountHint()

        fun refreshArmorFilter() {
            val base = currentPool()
            val q = searchInput.text?.toString()?.trim()?.lowercase() ?: ""
            filtered = if (q.isEmpty()) {
                base
            } else {
                base.filter {
                    it.armor.name.lowercase().contains(q) || it.armor.displayRank.lowercase() == q
                }
            }
            displayList.clear()
            displayList.addAll(filtered.map { formatArmorRow(it) })
            adapter.notifyDataSetChanged()
            updateCountHint()
        }

        cbShowBlockedArmorRef?.setOnCheckedChangeListener { _, checked ->
            showIneligible = checked
            refreshArmorFilter()
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refreshArmorFilter()
            }
        })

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
            val pickedEval = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val picked = pickedEval.armor
            if (pickedEval.blockReason != null) {
                Toast.makeText(
                    context,
                    "「${picked.name}」は装備できません: ${pickedEval.blockReason}",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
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
     * 購入済み所持品限定・部位＆習熟ルール適合装飾品ピッカー
     * （えびら／バレットポーチの武器習熟要件、矢弾収納具2個上限、ヴァルツガントレットの「他」不可、ステイブルフィート×キック排他に対応）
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
        data class EvaluatedAcc(val acc: MasterAccessory, val blockReason: String?)

        val ownedStrictRaw = strictSlotCandidates.filter { sheet.ownedAccessoryQuantity(it) > 0 }
        val ownedAllRaw = allAccessories.filter { sheet.ownedAccessoryQuantity(it) > 0 }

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
        var showIneligible = false

        var cbAllOtherRef: CheckBox? = null
        if (slot == "他") {
            val cbAll = CheckBox(context).apply {
                text = "所持している他部位の装飾品も「他」枠に表示（SW2.5任意装着ルール）"
                textSize = 10.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            }
            root.addView(cbAll)
            cbAllOtherRef = cbAll
        }

        val cbBlocked = CheckBox(context).apply {
            text = "条件不足で装備できない所持装飾品も理由付きで確認"
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
        }
        root.addView(cbBlocked)

        val countTv = TextView(context).apply {
            textSize = 11f
            setPadding(dp(context, 2), dp(context, 5), dp(context, 2), dp(context, 4))
        }
        root.addView(countTv)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, if (ownedStrictRaw.isEmpty() && slot != "他") 90 else 300)
            )
        }
        root.addView(listView)

        fun equippedElsewhereCount(a: MasterAccessory): Int =
            sheet.accessories.withIndex().count { (idx, entry) ->
                idx != currentAccessoryIndex && entry.name == a.name
            }

        fun evaluatePool(): List<EvaluatedAcc> {
            val raw = if (slot == "他" && allowAllInOtherSlot) ownedAllRaw else ownedStrictRaw
            return raw.map { a ->
                EvaluatedAcc(
                    acc = a,
                    blockReason = Sw25EquipRules.checkAccessoryEligibility(
                        sheet = sheet,
                        ma = a,
                        targetUiSlot = slot,
                        currentAccessoryIndex = currentAccessoryIndex,
                        allowAnyInOther = allowAllInOtherSlot
                    )
                )
            }
        }

        fun formatAccRow(ea: EvaluatedAcc): String {
            val a = ea.acc
            val ownedQty = sheet.ownedAccessoryQuantity(a)
            val usedElsewhere = equippedElsewhereCount(a)
            val stockTag = if (usedElsewhere >= ownedQty) "所持:$ownedQty ★他部位で装備中" else "所持:$ownedQty"
            val descShort = a.description.replace("\n", " ").take(46)
            return if (ea.blockReason == null) {
                "${a.name} [${a.slotPart.ifBlank { "任意" }} / $stockTag]" + if (descShort.isNotBlank()) "\n  $descShort" else ""
            } else {
                "⛔ ${a.name} 【装備不可】\n  理由: ${ea.blockReason}"
            }
        }

        var filtered = emptyList<EvaluatedAcc>()
        val displayList = ArrayList<String>()
        val adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, displayList)
        listView.adapter = adapter

        fun rebuildList() {
            val allEval = evaluatePool()
            val eligible = allEval.filter { it.blockReason == null }
            val blockedCount = allEval.size - eligible.size
            cbBlocked.visibility = if (blockedCount > 0) android.view.View.VISIBLE else android.view.View.GONE
            cbBlocked.text = "条件不足で装備できない所持装飾品も理由付きで確認 ($blockedCount 件)"

            val base = if (showIneligible || (eligible.isEmpty() && blockedCount > 0)) allEval else eligible
            val q = searchInput.text?.toString()?.trim()?.lowercase() ?: ""
            filtered = if (q.isEmpty()) {
                base
            } else {
                base.filter {
                    it.acc.name.lowercase().contains(q) || it.acc.description.lowercase().contains(q)
                }
            }
            displayList.clear()
            displayList.addAll(filtered.map { formatAccRow(it) })
            adapter.notifyDataSetChanged()

            if (eligible.isEmpty()) {
                countTv.text = if (allEval.isEmpty()) {
                    "装備可能な部位［$slot］の所持装飾品がありません（所持金: ${sheet.money} G）\n下の「ショップへ」で購入すると装備できます。"
                } else {
                    "所持装飾品のうち現在この部位に装備可能なものは 0 件です（条件不足: $blockedCount 件）"
                }
                countTv.setTextColor(ContextCompat.getColor(context, R.color.accent_amber))
            } else {
                countTv.text = "部位［$slot］装備可能 ${eligible.size} 件（現在: ${currentName.ifBlank { "未装備" }}）"
                countTv.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            }
        }

        cbAllOtherRef?.setOnCheckedChangeListener { _, checked ->
            allowAllInOtherSlot = checked
            rebuildList()
        }

        cbBlocked.setOnCheckedChangeListener { _, checked ->
            showIneligible = checked
            rebuildList()
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                rebuildList()
            }
        })

        rebuildList()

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
            val pickedEval = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val picked = pickedEval.acc
            if (pickedEval.blockReason != null) {
                Toast.makeText(
                    context,
                    "「${picked.name}」は装備できません: ${pickedEval.blockReason}",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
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
     * 戦闘特技枠ピッカー（武器習熟S・防具習熟S等の同カテゴリ前提チェック完全連動）
     */
    fun showFeatSlotPicker(
        context: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        slotTitle: String,
        currentValue: String,
        onlyDeclaration: Boolean = false,
        slotLevel: Int = sheet.adventurerLevel(),
        alreadyPickedFeats: Set<String> = emptySet(),
        isBattleDancerExtraSlot: Boolean = false,
        onSelected: (String) -> Unit
    ) {
        val allowVag = sheet.allowVagrantFeats || sheet.isVagrant
        val allFeats = db.searchFeats("")
            .filter { it.featType != "auto" }
            .filter { !onlyDeclaration || it.featType == "declaration" }
            .filter { !isBattleDancerExtraSlot || Sw25Calc.isEligibleForBattleDancerExtraSlot(it, allowVag) }

        data class Candidate(val feat: MasterFeat, val unmetReason: String?, val label: String)

        val normPickedSet = alreadyPickedFeats
            .map { it.removePrefix("《").removeSuffix("》").trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val allCandidates = allFeats.mapNotNull { f ->
            val isWildcard = f.name.contains("**") || f.name.contains("＊＊")
            val cleanFeatName = f.name.removePrefix("《").removeSuffix("》").trim()
            val isDup = !isWildcard && cleanFeatName in normPickedSet
            val baseUnmet = Sw25Calc.checkFeatPrerequisiteUnmetReason(f, sheet)
            val slotUnmet = if (baseUnmet == null && f.prerequisitesJson.contains("level")) {
                val reqDigits = Regex("([0-9]+)").find(f.prerequisitesJson)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                if (reqDigits > slotLevel) "Lv.${reqDigits}枠以降で習得可" else null
            } else null
            val unmet = when {
                isDup -> "他枠で習得済み"
                baseUnmet != null -> baseUnmet
                slotUnmet != null -> slotUnmet
                else -> null
            }
            if (unmet != null && !sheet.showUnmetRequirements) {
                null
            } else {
                val warn = if (unmet != null) " ⛔【$unmet】" else ""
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
            val cand = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val picked = cand.feat
            if (cand.unmetReason != null) {
                Toast.makeText(context, "「${picked.name}」は習得条件を満たしていません（${cand.unmetReason}）", Toast.LENGTH_LONG).show()
                return@setOnItemClickListener
            }
            if (picked.name.contains("**") || picked.name.contains("＊＊")) {
                dialog.dismiss()
                showMasteryCategorySubPicker(context, sheet, picked.name, normPickedSet, onSelected)
            } else {
                onSelected(picked.name)
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showMasteryCategorySubPicker(
        context: Context,
        sheet: CharacterSheet,
        templateName: String,
        alreadyPickedClean: Set<String> = emptySet(),
        onSelected: (String) -> Unit
    ) {
        val isArmor = templateName.contains("防具")
        val isMagicMp = templateName.contains("MP軽減")
        val isTierS = templateName.contains("習熟S") || templateName.contains("習熟Ｓ")
        val featsText = sheet.allFeatNamesCombined()

        val rawCats: List<String> = when {
            isMagicMp -> CharacterSheet.SKILL_DEFS
                .filter { it.key in CharacterSheet.MAGIC_SKILL_KEYS }
                .map { it.name }
            isArmor -> listOf("非金属鎧", "金属鎧", "盾")
            else -> Sw25EquipSort.WEAPON_CATEGORIES
        }

        val masteredA = if (isArmor) {
            Sw25EquipRules.extractMasteredCategories(featsText, "防具", "A")
        } else {
            Sw25EquipRules.extractMasteredCategories(featsText, "武器", "A")
        }

        val validCats = if (isTierS && !sheet.showUnmetRequirements && masteredA.isNotEmpty()) {
            rawCats.filter { it in masteredA }
        } else {
            rawCats
        }

        val labels = validCats.map { cat ->
            if (isTierS && cat !in masteredA) {
                "$cat 【要:同カテゴリの習熟A】"
            } else {
                cat
            }
        }.toTypedArray()

        StyledChoiceDialog.Builder(context)
            .setTitle("$templateName のカテゴリ選択")
            .setItems(labels) { _, which ->
                val chosenCat = validCats[which]
                if (isTierS && chosenCat !in masteredA && !sheet.showUnmetRequirements) {
                    Toast.makeText(
                        context,
                        "先に同カテゴリの習熟A（《${if (isArmor) "防具" else "武器"}習熟A/$chosenCat》）を習得してください",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setItems
                }
                val replaced = templateName.replace("**", chosenCat).replace("＊＊", chosenCat)
                val cleanRep = replaced.removePrefix("《").removeSuffix("》").trim()
                if (cleanRep in alreadyPickedClean) {
                    Toast.makeText(context, "「$replaced」は既に別の特技枠で習得済みです", Toast.LENGTH_LONG).show()
                    return@setItems
                }
                onSelected(replaced)
            }
            .setNegativeButton("キャンセル", null)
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
     * （メイガスアーツ準拠：1レベル1枠、枠ごとの段階解禁レベル、重複習得不可、騎芸・陣率の前提条件を厳密検証）
     */
    fun showArtSlotPicker(
        context: Context,
        db: Sw25Database,
        artCategoryKey: String,
        skillLv: Int,
        showUnmet: Boolean,
        slotLabel: String,
        currentValue: String,
        slotAcquireLv: Int = skillLv,
        alreadyPickedNames: Set<String> = emptySet(),
        onSelected: (String) -> Unit
    ) {
        val targetTypes = when (artCategoryKey) {
            "呪歌" -> listOf("呪歌", "終律")
            "鼓咆" -> listOf("鼓咆", "陣率")
            else -> listOf(artCategoryKey)
        }
        val allArts = targetTypes.flatMap { t -> db.searchArts("", t) }
        val normPicked = alreadyPickedNames
            .map { it.removePrefix("【").removeSuffix("】").trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        data class ArtCandidate(val art: MasterArt, val unmetReason: String?, val label: String)

        val candidates = allArts.mapNotNull { a ->
            val cleanName = a.name.removePrefix("【").removeSuffix("】").trim()
            val reqLv = a.level // SW2.5メイガスアーツ準拠（終律もLv1から習得可能）
            val prereq = CharacterSheet.extractArtPrerequisite(a)
            val unmetReason = when {
                cleanName in normPicked -> "他枠で習得済み"
                reqLv > skillLv -> "要技能Lv$reqLv（現在Lv$skillLv）"
                reqLv > slotAcquireLv -> "Lv.${reqLv}習得枠以降で選択可（この枠はLv.${slotAcquireLv}習得枠）"
                prereq != null && prereq !in normPicked -> "要前提:【$prereq】"
                else -> null
            }
            if (unmetReason != null && !showUnmet) {
                null
            } else {
                val warn = if (unmetReason != null) " ⛔【$unmetReason】" else ""
                val preHint = if (unmetReason == null && prereq != null) " (前提:$prereq)" else ""
                ArtCandidate(a, unmetReason, "[${a.artType} Lv.${a.level}] ${a.name}$preHint$warn\n  ${a.summary}")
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

        val infoTv = TextView(context).apply {
            text = "習得可能 ${candidates.count { it.unmetReason == null }} 件（1レベルにつき1つ習得・重複不可）"
            textSize = 10.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 2))
        }

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 320)
            ).apply { topMargin = dp(context, 4) }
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
        root.addView(infoTv)
        root.addView(listView)

        val dialog = AlertDialog.Builder(context)
            .setTitle("$slotLabel を選択")
            .setView(root)
            .setNegativeButton("枠をクリア") { _, _ -> onSelected("") }
            .setPositiveButton("閉じる", null)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val cand = filtered.getOrNull(position) ?: return@setOnItemClickListener
            if (cand.unmetReason != null) {
                Toast.makeText(
                    context,
                    "「${cand.art.name}」はこの枠に習得できません: ${cand.unmetReason}",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnItemClickListener
            }
            val picked = cand.art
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

        StyledChoiceDialog.Builder(context)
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
