package com.example.sw25floating.shop

import com.example.sw25floating.ui.StyledChoiceDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.AccessoryEntry
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.OwnedItemEntry
import com.example.sw25floating.character.Sw25EquipRules
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterShopItem
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort
import com.example.sw25floating.data.WorldFacility
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.WorldMapActivity
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

class ShopActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CHAR_ID = "extra_char_id"
        const val EXTRA_INITIAL_KIND = "extra_initial_kind"
        const val EXTRA_REGION_ID = "extra_region_id"
        const val EXTRA_FACILITY_ID = "extra_facility_id"
    }

    private lateinit var db: Sw25Database

    private lateinit var spCharacter: Spinner
    private lateinit var tvMoney: TextView
    private lateinit var spRegion: Spinner
    private lateinit var spFacility: Spinner
    private lateinit var tvFacilityInfo: TextView
    private lateinit var tabBuy: TextView
    private lateinit var tabSell: TextView
    private lateinit var layoutFilters: LinearLayout
    private lateinit var spKind: Spinner
    private lateinit var spSubCat: Spinner
    private lateinit var spSort: Spinner
    private lateinit var etSearch: EditText
    private lateinit var cbAffordable: CheckBox
    private lateinit var cbSpecialtyOnly: CheckBox
    private lateinit var btnBargainAbyss: Button
    private lateinit var tvListHeader: TextView
    private lateinit var lvItems: ListView

    private var characters: List<CharacterSheet> = emptyList()
    private var activeCharId: String = ""

    private var regions: List<WorldRegion> = emptyList()
    private var regionShops: List<WorldFacility> = emptyList()
    private var allRegionFacilities: List<WorldFacility> = emptyList()
    private var allCatalogItems: List<MasterShopItem> = emptyList()
    private var cachedWeapons: List<MasterWeapon> = emptyList()
    private var cachedArmors: List<MasterArmor> = emptyList()
    private var cachedAccessories: List<MasterAccessory> = emptyList()

    private var isSellMode: Boolean = false
    private var isBindingSpinners: Boolean = false

    private var displayedBuyItems: List<MasterShopItem> = emptyList()
    private var displayedOwnedItems: List<OwnedItemEntry> = emptyList()
    private var activeRecommendationMap: Map<String, ShopRecommendationEngine.ItemRecommendation> = emptyMap()
    private var pinnedRecommendedCount: Int = 0
    private var pinnedSpecialtyCount: Int = 0
    private var latestDiagnosis: ShopRecommendationEngine.CharacterDiagnosis? = null
    private lateinit var listAdapter: ShopListAdapter

    private val kindOptions = listOf(
        "" to "すべて（全カテゴリ）",
        "weapon" to "武器",
        "armor" to "鎧（非金属・金属）",
        "shield" to "盾",
        "accessory" to "装飾品",
        "potion" to "薬草・ポーション",
        "ammo" to "矢弾",
        "skill_item" to "技能・魔晶石",
        "gear" to "冒険道具・一般"
    )

    private val sortOptions = listOf(
        "cat_price_asc" to "値段順(安→高)",
        "cat_price_desc" to "値段順(高→安)",
        "flat_price_asc" to "値段順(全横断)",
        "cat_rank_name" to "ランク・名前順"
    )

    private val importModLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val summary = DataPackImporter.importJsonPack(db, raw)
                        reloadCatalogAndRegions()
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
                    Toast.makeText(this, "MODサンプルJSONを書き出しました。編集してMOD追加から読み込めます。", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "書き出し失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_shop)

        db = Sw25Database.getInstance(this)
        bindViews()

        listAdapter = ShopListAdapter()
        lvItems.adapter = listAdapter

        setupCharacters(intent.getStringExtra(EXTRA_CHAR_ID) ?: "")
        setupFilterSpinners(intent.getStringExtra(EXTRA_INITIAL_KIND) ?: "")
        reloadCatalogAndRegions()
        setupListeners()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun bindViews() {
        spCharacter = findViewById(R.id.sp_shop_character)
        tvMoney = findViewById(R.id.tv_shop_money)
        spRegion = findViewById(R.id.sp_shop_region)
        spFacility = findViewById(R.id.sp_shop_facility)
        tvFacilityInfo = findViewById(R.id.tv_shop_facility_info)
        tabBuy = findViewById(R.id.tab_shop_buy)
        tabSell = findViewById(R.id.tab_shop_sell)
        layoutFilters = findViewById(R.id.layout_shop_filters)
        spKind = findViewById(R.id.sp_shop_kind)
        spSubCat = findViewById(R.id.sp_shop_subcat)
        spSort = findViewById(R.id.sp_shop_sort)
        etSearch = findViewById(R.id.et_shop_search)
        cbAffordable = findViewById(R.id.cb_shop_affordable)
        cbSpecialtyOnly = findViewById(R.id.cb_shop_specialty_only)
        btnBargainAbyss = findViewById(R.id.btn_shop_bargain_abyss)
        tvListHeader = findViewById(R.id.tv_shop_list_header)
        lvItems = findViewById(R.id.lv_shop_items)
    }

    private fun activeSheet(): CharacterSheet {
        val found = characters.firstOrNull { it.id == activeCharId } ?: characters.firstOrNull()
        if (found != null) return found
        val created = CharacterSheet(characterName = "新規冒険者", money = 1200, inventoryInitialized = true)
        characters = CharacterRepository.upsert(this, created)
        activeCharId = created.id
        return characters.first()
    }

    private fun saveUpdatedSheet(updated: CharacterSheet) {
        characters = CharacterRepository.upsert(this, updated)
        activeCharId = updated.id
        PresetRepository.onCharacterSaved(this, updated)
        refreshTopCharacterUi()
        refreshList()
    }

    private fun setupCharacters(preferredCharId: String) {
        characters = CharacterRepository.loadAll(this)
        if (characters.isEmpty()) {
            val starter = CharacterSheet(characterName = "新規冒険者", money = 1200, inventoryInitialized = true)
            characters = CharacterRepository.upsert(this, starter)
            PresetRepository.onCharacterSaved(this, starter)
        }
        val linkedId = PresetRepository.getLinkedCharacterId(this)
        activeCharId = when {
            preferredCharId.isNotBlank() && characters.any { it.id == preferredCharId } -> preferredCharId
            linkedId.isNotBlank() && characters.any { it.id == linkedId } -> linkedId
            else -> characters.first().id
        }
        refreshTopCharacterUi()
    }

    private fun refreshTopCharacterUi() {
        isBindingSpinners = true
        try {
            val labels = characters.map { "${it.characterName} (Lv.${it.adventurerLevel()})" }
            spCharacter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            val idx = characters.indexOfFirst { it.id == activeCharId }.coerceAtLeast(0)
            spCharacter.setSelection(idx)
        } finally {
            isBindingSpinners = false
        }
        val sheet = activeSheet()
        tvMoney.text = "${fmtNum(sheet.money)} G"
        val totalOwnedKinds = sheet.ownedInventory.count { it.quantity > 0 }
        tabSell.text = "売却・所持品 ($totalOwnedKinds)"
    }

    private fun setupFilterSpinners(initialKind: String) {
        isBindingSpinners = true
        try {
            spKind.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, kindOptions.map { it.second })
            val kIdx = kindOptions.indexOfFirst { it.first == initialKind }
            if (kIdx >= 0) spKind.setSelection(kIdx)

            spSort.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, sortOptions.map { it.second })
            rebuildSubCategorySpinner()
        } finally {
            isBindingSpinners = false
        }
    }

    private fun currentSelectedKind(): String =
        kindOptions.getOrNull(spKind.selectedItemPosition)?.first ?: ""

    private fun rebuildSubCategorySpinner() {
        val kind = currentSelectedKind()
        val subList = Sw25EquipSort.shopSubCategoriesForKind(kind)
        val subs = if (subList.size >= 2) listOf("すべて") + subList else listOf("すべて")
        spSubCat.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, subs)
    }

    private fun reloadCatalogAndRegions() {
        allCatalogItems = db.loadShopCatalogItems()
        cachedWeapons = db.searchWeapons(limit = 600)
        cachedArmors = db.searchArmors(limit = 300)
        cachedAccessories = db.loadAccessories()
        val allUnlocked = db.loadWorldRegions().filter { it.unlocked }
        if (allUnlocked.isEmpty()) return

        // 現在地の街にある店舗にのみアクセスできるよう厳密制限（遠隔地の店舗へのワープ購入を禁止）
        val partyRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val requestedRegId = intent.getStringExtra(EXTRA_REGION_ID)?.takeIf { it.isNotBlank() }
            ?.let { db.resolveCanonicalRegionId(it) }
        if (requestedRegId != null && requestedRegId != partyRegId) {
            Toast.makeText(this, "現在滞在している場所の店舗にのみアクセスできます", Toast.LENGTH_SHORT).show()
        }
        val currentOnlyRegion = allUnlocked.firstOrNull { it.id == partyRegId } ?: allUnlocked.first()
        regions = listOf(currentOnlyRegion)

        isBindingSpinners = true
        try {
            spRegion.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("📍 ${currentOnlyRegion.name.substringBefore("（")}")
            )
            spRegion.setSelection(0)
            spRegion.isEnabled = false
            spRegion.isClickable = false
            val prefFac = if (requestedRegId == null || requestedRegId == partyRegId) {
                intent.getStringExtra(EXTRA_FACILITY_ID).orEmpty()
            } else ""
            reloadShopsForRegion(currentOnlyRegion.id, prefFac)
        } finally {
            isBindingSpinners = false
        }
        refreshList()
    }

    private fun reloadShopsForRegion(regionId: String, preferredFacilityId: String = "") {
        allRegionFacilities = db.loadWorldFacilities(regionId = regionId)
        regionShops = allRegionFacilities.filter { it.facilityType == "shop" }
        spFacility.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            regionShops.map { it.name }.ifEmpty { listOf("店舗なし") }
        )
        if (preferredFacilityId.isNotBlank()) {
            val fIdx = regionShops.indexOfFirst { it.id == preferredFacilityId }
            if (fIdx >= 0) spFacility.setSelection(fIdx)
        }
        updateFacilityBanner()
    }

    private fun currentShopFacility(): WorldFacility? =
        regionShops.getOrNull(spFacility.selectedItemPosition) ?: regionShops.firstOrNull()

    private fun updateFacilityBanner() {
        val region = regions.getOrNull(spRegion.selectedItemPosition)
        val shop = currentShopFacility()
        val otherFacilities = allRegionFacilities.filter { it.facilityType != "shop" }
        val upcomingNote = if (otherFacilities.isNotEmpty()) {
            "\n地域内施設（🗺世界地図で利用可）: " + otherFacilities.joinToString(" ／ ") { it.name }
        } else {
            ""
        }
        btnBargainAbyss.visibility = if (shop?.supportsBargainAbyss == true) View.VISIBLE else View.GONE
        if (shop == null) {
            tvFacilityInfo.text = "⚠️ 現在地「${region?.name ?: "この場所"}」には営業中の店舗がありません。売買を行うには『現在地・移動』から商店のある街へ移動してください（所持品の確認・消費のみ可能）。" + upcomingNote
        } else {
            val buyPct = (shop.priceRate * 100).roundToInt()
            val sellPct = (shop.sellRate * 100).roundToInt()
            val specCnt = shop.specialItemIds.size
            val specNote = if (specCnt > 0) " ／ 🌟地域特産・限定${specCnt}種" else ""
            tvFacilityInfo.text = "${shop.description}［販売:${buyPct}% ／ 買取:${sellPct}% ／ 上限:${shop.maxRank}ランク$specNote］$upcomingNote"
        }
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btn_shop_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_shop_mod).setOnClickListener { showModPackManagerDialog() }
        findViewById<Button>(R.id.btn_shop_recommend_info).setOnClickListener { showRecommendationDiagnosisDialog() }
        findViewById<Button>(R.id.btn_shop_open_worldmap).setOnClickListener {
            val regId = regions.getOrNull(spRegion.selectedItemPosition)?.id ?: ""
            startActivity(
                Intent(this, WorldMapActivity::class.java)
                    .putExtra(WorldMapActivity.EXTRA_FOCUS_REGION_ID, regId)
            )
        }
        btnBargainAbyss.setOnClickListener { showBargainAbyssWeaponDialog() }

        tabBuy.setOnClickListener { switchMode(sell = false) }
        tabSell.setOnClickListener { switchMode(sell = true) }

        spCharacter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (isBindingSpinners) return
                val picked = characters.getOrNull(pos) ?: return
                if (picked.id != activeCharId) {
                    activeCharId = picked.id
                    PresetRepository.switchLinkedCharacter(this@ShopActivity, picked.id)
                    val rIdx = regions.indexOfFirst { it.id == picked.currentRegionId }
                    if (rIdx >= 0 && spRegion.selectedItemPosition != rIdx) {
                        spRegion.setSelection(rIdx)
                    }
                    refreshTopCharacterUi()
                    refreshList()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spRegion.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (isBindingSpinners) return
                val reg = regions.getOrNull(pos) ?: return
                val cur = activeSheet()
                if (cur.currentRegionId != reg.id) {
                    characters = CharacterRepository.upsert(this@ShopActivity, cur.copy(currentRegionId = reg.id))
                }
                isBindingSpinners = true
                try {
                    reloadShopsForRegion(reg.id)
                } finally {
                    isBindingSpinners = false
                }
                refreshList()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spFacility.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (isBindingSpinners) return
                updateFacilityBanner()
                refreshList()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spKind.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (isBindingSpinners) return
                isBindingSpinners = true
                try {
                    rebuildSubCategorySpinner()
                } finally {
                    isBindingSpinners = false
                }
                refreshList()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val simpleRefreshListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (!isBindingSpinners) refreshList()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spSubCat.onItemSelectedListener = simpleRefreshListener
        spSort.onItemSelectedListener = simpleRefreshListener

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refreshList()
            }
        })

        cbAffordable.setOnCheckedChangeListener { _, _ -> refreshList() }
        cbSpecialtyOnly.setOnCheckedChangeListener { _, _ -> refreshList() }

        lvItems.setOnItemClickListener { _, _, position, _ ->
            if (isSellMode) {
                val owned = displayedOwnedItems.getOrNull(position) ?: return@setOnItemClickListener
                showSellOrUseDialog(owned)
            } else {
                val shopItem = displayedBuyItems.getOrNull(position) ?: return@setOnItemClickListener
                showPurchaseDialog(shopItem)
            }
        }
    }

    private fun switchMode(sell: Boolean) {
        isSellMode = sell
        if (sell) {
            tabSell.setBackgroundResource(R.drawable.bg_tab_active)
            tabSell.setTextColor(0xFFFFFFFF.toInt())
            tabBuy.setBackgroundResource(R.drawable.bg_tab_inactive)
            tabBuy.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            layoutFilters.visibility = View.GONE
        } else {
            tabBuy.setBackgroundResource(R.drawable.bg_tab_active)
            tabBuy.setTextColor(0xFFFFFFFF.toInt())
            tabSell.setBackgroundResource(R.drawable.bg_tab_inactive)
            tabSell.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            layoutFilters.visibility = View.VISIBLE
        }
        refreshList()
    }

    private fun calcBuyPrice(item: MasterShopItem, shop: WorldFacility?): Int {
        val rate = shop?.categoryPriceMultiplier(item.kind) ?: 1.0
        return (item.basePrice * rate).roundToInt().coerceAtLeast(0)
    }

    private fun calcSellPrice(unitBasePrice: Int, shop: WorldFacility?): Int {
        val rate = shop?.sellRate ?: 0.5
        return (unitBasePrice * rate).toInt().coerceAtLeast(0)
    }

    private fun refreshList() {
        val sheet = activeSheet()
        val shop = currentShopFacility()

        if (isSellMode) {
            displayedOwnedItems = sheet.ownedInventory.filter { it.quantity > 0 }
            tvListHeader.text = if (shop == null) {
                "「${sheet.characterName}」の所持品 ${displayedOwnedItems.size}種（現在地に店舗がないため売却不可・消費のみ可）"
            } else {
                val sellPct = (shop.sellRate * 100).roundToInt()
                "「${sheet.characterName}」の所持インベントリ ${displayedOwnedItems.size} 種（タップで売却［${sellPct}%］または消費）"
            }
            listAdapter.notifyDataSetChanged()
            return
        }

        if (shop == null) {
            displayedBuyItems = emptyList()
            pinnedRecommendedCount = 0
            pinnedSpecialtyCount = 0
            activeRecommendationMap = emptyMap()
            tvListHeader.text = "現在地に店舗がないため購入できる商品はありません（街へ移動してください）"
            listAdapter.notifyDataSetChanged()
            return
        }

        val maxRankOrd = Sw25EquipSort.rankOrder(shop.maxRank)
        val allowedKinds = shop?.allowedKinds ?: emptyList()
        val specialIds = shop?.specialItemIds ?: emptySet()
        val excludeMag = shop?.excludeMagical ?: false

        val selectedKind = currentSelectedKind()
        val selectedSub = spSubCat.selectedItem?.toString() ?: "すべて"
        val query = etSearch.text.toString().trim().lowercase()
        val onlyAffordable = cbAffordable.isChecked
        val onlySpecialty = cbSpecialtyOnly.isChecked

        var list = allCatalogItems.filter { item ->
            val isSpecialHere = item.id in specialIds
            if (item.name.startsWith("粗製のマテリアルカード")) return@filter false
            val onShelf = item.isForSale || isSpecialHere
            if (!onShelf) return@filter false
            if (onlySpecialty && !isSpecialHere && !item.isRegionalSpecialty) return@filter false

            if (!isSpecialHere) {
                if (allowedKinds.isNotEmpty() && item.kind !in allowedKinds) return@filter false
                if (item.rank.isNotBlank() && item.rank != "-" && Sw25EquipSort.rankOrder(item.rank) > maxRankOrd) {
                    return@filter false
                }
                if (excludeMag && item.isMagical) return@filter false
            }

            if (selectedKind.isNotEmpty() && item.kind != selectedKind) return@filter false
            if (selectedSub != "すべて" && item.subCategoryJa != selectedSub) return@filter false

            if (onlyAffordable && calcBuyPrice(item, shop) > sheet.money) return@filter false

            if (query.isNotEmpty()) {
                val hit = item.name.lowercase().contains(query) ||
                    item.subCategoryJa.lowercase().contains(query) ||
                    item.statsSummary.lowercase().contains(query) ||
                    item.description.lowercase().contains(query)
                if (!hit) return@filter false
            }
            true
        }

        val sortMode = sortOptions.getOrNull(spSort.selectedItemPosition)?.first ?: "cat_price_asc"
        val priceFn: (MasterShopItem) -> Int = { calcBuyPrice(it, shop) }
        val sortedRegular = when (sortMode) {
            "cat_price_desc" -> list.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = true, priceDescending = true)
            )
            "flat_price_asc" -> list.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = false, priceDescending = false)
            )
            "cat_rank_name" -> list.sortedWith(Sw25EquipSort.buildShopCategoryRankComparator())
            else -> list.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = true, priceDescending = false)
            )
        }

        // キャラクターデータに基づくおすすめ自動判断＆最上段配置（検索キーワード未入力時または一致商品の範囲内で抽出）
        val diagnosis = ShopRecommendationEngine.diagnoseAndRecommend(
            sheet = sheet,
            shelfItems = sortedRegular,
            priceCalc = priceFn,
            allWeapons = cachedWeapons,
            allArmors = cachedArmors,
            allAccessories = cachedAccessories,
            isFilteredCategory = selectedKind.isNotEmpty()
        )
        latestDiagnosis = diagnosis
        val recs = diagnosis.recommendations
        val recIds = recs.map { it.item.id }.toSet()
        activeRecommendationMap = recs.associateBy { it.item.id }

        // 最上段におすすめ品を配置し、続いてこの街の地域特産・限定入荷品、その下にカテゴリ順→小分類順→値段順の全商品ラインナップを並べる
        val pinnedTop = recs.map { it.item }
        val specialtyPinned = if (!onlySpecialty && query.isEmpty() && selectedKind.isEmpty() && specialIds.isNotEmpty()) {
            sortedRegular
                .filter { (it.id in specialIds || it.isRegionalSpecialty) && it.id !in recIds }
                .sortedBy { priceFn(it) }
        } else {
            emptyList()
        }
        val bodyItems = if (query.isEmpty()) {
            sortedRegular
        } else {
            sortedRegular.filter { it.id !in recIds }
        }
        pinnedRecommendedCount = pinnedTop.size
        pinnedSpecialtyCount = specialtyPinned.size
        displayedBuyItems = pinnedTop + specialtyPinned + bodyItems

        val recSummary = if (pinnedRecommendedCount > 0) "★おすすめ ${pinnedRecommendedCount}件 ＋ " else ""
        val specSummary = if (pinnedSpecialtyCount > 0) "🌟地域特産 ${pinnedSpecialtyCount}件 ＋ " else ""
        val orderHint = if (selectedKind.isEmpty() || selectedSub == "すべて") "カテゴリ・小分類・値段順" else "値段順"
        tvListHeader.text = "${recSummary}${specSummary}商品 ${sortedRegular.size} 件［$orderHint］"
        listAdapter.notifyDataSetChanged()
    }

    private fun countOwnedOfItem(sheet: CharacterSheet, item: MasterShopItem): Int =
        sheet.ownedInventory
            .filter { it.itemId == item.id || (it.name == item.name && it.kind == item.kind) }
            .sumOf { it.quantity }

    private fun countCurrentlyEquipped(sheet: CharacterSheet, entry: OwnedItemEntry): Int = when (entry.kind) {
        "weapon" -> {
            val matching = sheet.weapons.filter { it.name == entry.name }
            if (matching.isEmpty()) 0 else matching.groupingBy { it.usage }.eachCount().values.maxOrNull() ?: 1
        }
        "armor", "shield" -> sheet.armors.count { it.name == entry.name }
        else -> sheet.accessories.count { it.name == entry.name }
    }

    private data class ShopEquipEvaluation(
        val isEquippableKind: Boolean,
        val canEquipNow: Boolean,
        val badgeNote: String? = null,
        val isHardBlock: Boolean = false
    )

    private fun evaluateShopItemEquipStatus(sheet: CharacterSheet, item: MasterShopItem): ShopEquipEvaluation {
        return when (item.kind) {
            "weapon" -> {
                val modes = cachedWeapons.filter { it.id == item.id || it.name == item.name }
                if (modes.isEmpty()) return ShopEquipEvaluation(true, true)
                val evals = modes.map { Sw25EquipRules.evaluateWeaponEligibility(sheet, it) }
                val ok = evals.firstOrNull { it.canEquip }
                if (ok != null) {
                    val skName = if (modes.first().displayCategory == "ガン") "シューター+マギテック"
                    else (CharacterSheet.SKILL_DEF_MAP[ok.recommendedSkillKey]?.name ?: "")
                    ShopEquipEvaluation(true, true, badgeNote = if (skName.isNotEmpty()) "装備可($skName)" else null)
                } else {
                    ShopEquipEvaluation(true, false, badgeNote = "⛔ ${evals.first().reason}", isHardBlock = true)
                }
            }
            "armor", "shield" -> {
                val ma = cachedArmors.firstOrNull { it.id == item.id || it.name == item.name }
                    ?: return ShopEquipEvaluation(true, true)
                val reason = Sw25EquipRules.checkArmorEligibility(sheet, ma)
                if (reason != null) {
                    ShopEquipEvaluation(true, false, badgeNote = "⛔ $reason", isHardBlock = true)
                } else {
                    val tmp = ArmorEntry(name = ma.name, category = ma.displayCategory, reqStr = ma.reqStr, evaMod = ma.eva, defPoint = ma.def)
                    val magWarn = Sw25EquipRules.calcArmorMagicPenaltyNote(sheet, listOf(tmp))
                    ShopEquipEvaluation(true, true, badgeNote = magWarn?.let { "⚠ $it" }, isHardBlock = false)
                }
            }
            else -> {
                val ma = cachedAccessories.firstOrNull { it.id == item.id || it.name == item.name }
                    ?: return ShopEquipEvaluation(false, false)
                var firstErr: String? = null
                val anyValidSlot = CharacterSheet.ACCESSORY_SLOTS.any { slot ->
                    val err = Sw25EquipRules.checkAccessoryEligibility(sheet, ma, slot, currentAccessoryIndex = -1, allowAnyInOther = false)
                    if (err == null) true else {
                        if (firstErr == null && !err.startsWith("部位［")) firstErr = err
                        false
                    }
                }
                if (anyValidSlot) {
                    val extraNote = if (ma.name == "レースアップコルセット" && sheet.skillLevel("lvBat") < 3) {
                        "⚠ 防護点+1は要バトルダンサーLv3"
                    } else null
                    ShopEquipEvaluation(true, true, badgeNote = extraNote)
                } else {
                    ShopEquipEvaluation(true, false, badgeNote = "⛔ ${firstErr ?: "装備条件を満たしていません"}", isHardBlock = true)
                }
            }
        }
    }

    // ==================== 購入ダイアログ（個数ステッパー＆即装備対応） ====================
    private fun showPurchaseDialog(item: MasterShopItem) {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        val unitBuyPrice = calcBuyPrice(item, shop)
        var qty = 1

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }

        val equipStatus = evaluateShopItemEquipStatus(sheet, item)
        val recInfo = activeRecommendationMap[item.id]

        if (recInfo != null) {
            root.addView(TextView(this).apply {
                text = "★おすすめ［${recInfo.badge}］\n${recInfo.reason}"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.accent_amber))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            })
        }

        root.addView(TextView(this).apply {
            text = item.statsSummary + if (item.description.isNotBlank()) "\n\n${item.description}" else ""
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_secondary))
        })

        equipStatus.badgeNote?.let { note ->
            root.addView(TextView(this).apply {
                text = if (equipStatus.isHardBlock) {
                    "$note\n※購入して所持品に保管することは可能です（条件を満たした時点で装備可能になります）"
                } else {
                    note
                }
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(8), 0, 0)
                setTextColor(
                    ContextCompat.getColor(
                        this@ShopActivity,
                        if (equipStatus.isHardBlock) R.color.accent_red else R.color.accent_amber
                    )
                )
            })
        }

        val stepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        val tvQty = TextView(this).apply {
            text = "1 個"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(36))
        }

        val tvCalcInfo = TextView(this).apply {
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(4))
        }

        fun updateCalcText() {
            tvQty.text = "$qty 個"
            val total = unitBuyPrice * qty
            val remain = sheet.money - total
            if (remain >= 0) {
                tvCalcInfo.text = "単価: ${fmtNum(unitBuyPrice)} G × $qty = 合計 ${fmtNum(total)} G\n購入後所持金: ${fmtNum(sheet.money)} G → ${fmtNum(remain)} G"
                tvCalcInfo.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
            } else {
                tvCalcInfo.text = "合計 ${fmtNum(total)} G （所持金が ${fmtNum(-remain)} G 不足しています）"
                tvCalcInfo.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
            }
        }

        fun makeQtyBtn(lbl: String, delta: Int): TextView = TextView(this).apply {
            text = lbl
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_primary))
            setBackgroundResource(R.drawable.bg_stepper_btn)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(36)).apply { marginEnd = dp(4) }
            setOnClickListener {
                qty = (qty + delta).coerceIn(1, 99)
                updateCalcText()
            }
        }

        stepRow.addView(TextView(this).apply {
            text = "購入数:"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        stepRow.addView(makeQtyBtn("－", -1))
        stepRow.addView(tvQty)
        stepRow.addView(makeQtyBtn("＋", 1))
        stepRow.addView(makeQtyBtn("+5", 5))
        root.addView(stepRow)
        root.addView(tvCalcInfo)
        updateCalcText()

        val builder = AlertDialog.Builder(this)
            .setTitle("購入: ${item.name}")
            .setView(root)
            .setPositiveButton("購入する") { _, _ ->
                executePurchase(item, unitBuyPrice, qty, autoEquip = false)
            }
            .setNegativeButton("キャンセル", null)

        if (equipStatus.isEquippableKind && equipStatus.canEquipNow) {
            builder.setNeutralButton("購入してすぐ装備") { _, _ ->
                executePurchase(item, unitBuyPrice, qty, autoEquip = true)
            }
        }
        builder.show()
    }

    private fun executePurchase(item: MasterShopItem, unitBuyPrice: Int, qty: Int, autoEquip: Boolean) {
        val sheet = activeSheet()
        val totalCost = unitBuyPrice * qty
        if (sheet.money < totalCost) {
            Toast.makeText(this, "所持金が不足しています（必要: ${fmtNum(totalCost)} G / 所持: ${fmtNum(sheet.money)} G）", Toast.LENGTH_SHORT).show()
            return
        }

        val inv = sheet.ownedInventory.toMutableList()
        val existIdx = inv.indexOfFirst { it.itemId == item.id || (it.name == item.name && it.kind == item.kind) }
        if (existIdx >= 0) {
            val cur = inv[existIdx]
            inv[existIdx] = cur.copy(quantity = cur.quantity + qty)
        } else {
            inv.add(
                OwnedItemEntry(
                    itemId = item.id,
                    name = item.name,
                    kind = item.kind,
                    subCategory = item.subCategoryJa,
                    unitPrice = item.basePrice,
                    quantity = qty
                )
            )
        }

        val shopLabelBuy = currentShopFacility()?.name ?: "ショップ"
        var updated = sheet.withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = "自動/ショップ購入",
            expDelta = 0,
            moneyDelta = -totalCost,
            reason = "「${item.name}」×$qty 購入（$shopLabelBuy）",
            newMoney = sheet.money - totalCost
        ).copy(
            ownedInventory = inv,
            inventoryInitialized = true
        )

        var equippedMsg = ""
        if (item.id.startsWith("mount_rent_") || item.id.startsWith("mount_buy_") || item.id == "gear_rider_mini_bike_sphere") {
            val isBuy = item.id.startsWith("mount_buy_")
            val mId = when {
                item.id == "gear_rider_mini_bike_sphere" -> "mount_magitech_magic_minibike"
                isBuy -> item.id.removePrefix("mount_buy_")
                else -> item.id.removePrefix("mount_rent_")
            }
            val cleanName = item.name.removePrefix("【騎獣レンタル】").removePrefix("【騎獣購入】")
                .let { if (item.id == "gear_rider_mini_bike_sphere") "魔動ミニバイク" else it }
            updated = updated.copy(
                mountConfig = updated.mountConfig.copy(
                    enabled = true,
                    mountId = mId,
                    customName = cleanName,
                    contractType = if (isBuy) "owned" else "rental"
                )
            )
            equippedMsg = "（契約騎獣「$cleanName」を同行設定しました）"
        } else if (item.name.startsWith("騎獣用の鎧") && updated.mountConfig.enabled) {
            updated = updated.copy(mountConfig = updated.mountConfig.copy(armorItemName = item.name))
            equippedMsg = "（契約騎獣に「${item.name}」を装着しました）"
        } else if (autoEquip) {
            val (afterEquip, msg) = autoEquipPurchasedItem(updated, item)
            updated = afterEquip
            if (msg.isNotBlank()) equippedMsg = "（$msg）"
        }

        saveUpdatedSheet(updated)
        Toast.makeText(
            this,
            "「${item.name}」×$qty を ${fmtNum(totalCost)} G で購入しました$equippedMsg",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun autoEquipPurchasedItem(sheet: CharacterSheet, item: MasterShopItem): Pair<CharacterSheet, String> {
        return when (item.kind) {
            "weapon" -> {
                val modes = cachedWeapons.filter { it.id == item.id || it.name == item.name }
                if (modes.isEmpty()) return sheet to ""
                val pickedPair = modes.firstNotNullOfOrNull { cand ->
                    val ev = Sw25EquipRules.evaluateWeaponEligibility(sheet, cand)
                    if (ev.canEquip) cand to ev else null
                } ?: return sheet to "装備条件未達のため所持品へ保管"
                val (mw, ev) = pickedPair
                val autoNote = if (mw.description.contains("防護点+1")) "@防護点+1" else ""
                val entry = WeaponEntry(
                    name = mw.name,
                    usage = mw.usage,
                    reqStr = mw.reqStr,
                    hitMod = mw.hit,
                    k = mw.k,
                    critical = mw.c,
                    extraDb = mw.db,
                    category = mw.displayCategory,
                    skillKey = ev.recommendedSkillKey,
                    note = autoNote
                )
                val wList = sheet.weapons.toMutableList()
                val replaceIdx = wList.indexOfFirst { it.name.isBlank() || it.name == "武器" || it.name == "パンチ" }
                if (replaceIdx >= 0) {
                    wList[replaceIdx] = entry
                    sheet.copy(weapons = wList) to "武器#${replaceIdx + 1}に装備"
                } else {
                    wList.add(entry)
                    sheet.copy(weapons = wList) to "武器#${wList.size}に追加装備"
                }
            }
            "armor", "shield" -> {
                val ma = cachedArmors.firstOrNull { it.id == item.id || it.name == item.name }
                    ?: return sheet to ""
                val err = Sw25EquipRules.checkArmorEligibility(sheet, ma)
                if (err != null) return sheet to "装備条件未達のため所持品へ保管"
                val isShield = ma.displayCategory == "盾"
                val aList = sheet.armors.toMutableList()
                val targetIdx = if (isShield) {
                    aList.indexOfFirst { it.category == "盾" && it.name.isBlank() }
                        .takeIf { it >= 0 } ?: aList.indexOfFirst { it.category == "盾" }
                } else {
                    aList.indexOfFirst { it.category != "盾" && it.category != "その他" && it.name.isBlank() }
                        .takeIf { it >= 0 } ?: aList.indexOfFirst { it.category != "盾" && it.category != "その他" }
                }
                val newEntry = ArmorEntry(
                    name = ma.name,
                    category = ma.displayCategory,
                    reqStr = ma.reqStr,
                    evaMod = ma.eva,
                    defPoint = ma.def,
                    equipped = true
                )
                val slotNum: Int
                if (targetIdx != null && targetIdx >= 0) {
                    aList[targetIdx] = newEntry
                    slotNum = targetIdx
                } else {
                    aList.add(newEntry)
                    slotNum = aList.lastIndex
                }
                val combos = sheet.armorCombos.toMutableList()
                if (combos.isNotEmpty()) {
                    val first = combos[0]
                    if (slotNum !in first.checkedIndices) {
                        combos[0] = first.copy(checkedIndices = (first.checkedIndices + slotNum).distinct().sorted())
                    }
                }
                sheet.copy(armors = aList, armorCombos = combos) to "${ma.displayCategory}に装備"
            }
            else -> {
                val ma = cachedAccessories.firstOrNull { it.id == item.id || it.name == item.name }
                    ?: return sheet to ""
                val accList = sheet.accessories.toMutableList()
                val openIdx = accList.indices.firstOrNull { idx ->
                    accList[idx].name.isBlank() &&
                        Sw25EquipRules.checkAccessoryEligibility(
                            sheet = sheet,
                            ma = ma,
                            targetUiSlot = accList[idx].slot,
                            currentAccessoryIndex = idx,
                            allowAnyInOther = false
                        ) == null
                } ?: accList.indices.firstOrNull { idx ->
                    accList[idx].name.isBlank() &&
                        Sw25EquipRules.checkAccessoryEligibility(
                            sheet = sheet,
                            ma = ma,
                            targetUiSlot = accList[idx].slot,
                            currentAccessoryIndex = idx,
                            allowAnyInOther = true
                        ) == null
                } ?: return sheet to "装備可能な空き装飾枠なし(所持品へ保管)"

                val atTag = ma.atModifier.ifBlank { suggestAccessoryAtTag(ma.name) }
                val descNote = listOf(atTag, ma.description.take(40)).filter { it.isNotBlank() }.joinToString(" ")
                accList[openIdx] = accList[openIdx].copy(name = ma.name, note = descNote)
                sheet.copy(accessories = accList) to "装飾品［${accList[openIdx].slot}］に装備"
            }
        }
    }

    private fun suggestAccessoryAtTag(name: String): String = when {
        name.contains("巧みの指輪") -> "@器用度増強+1"
        name.contains("俊足の指輪") || name.contains("疾風の指輪") -> "@敏捷度増強+1"
        name.contains("剛力の指輪") || name.contains("怪力の指輪") -> "@筋力増強+1"
        name.contains("知性の指輪") || name.contains("叡智の指輪") -> "@知力増強+1"
        name.contains("宗匠の腕輪") -> "@器用度増強+2"
        name.contains("疾風の腕輪") -> "@敏捷度増強+2"
        name.contains("怪力の腕輪") -> "@筋力増強+2"
        name.contains("叡智の腕輪") -> "@知力増強+2"
        name.contains("叡智のとんがり帽子") -> "@魔物知識+2"
        name.contains("とんがり帽子") -> "@魔物知識+1"
        name.contains("ブラックベルト") || name.contains("アイソアーマスク") -> "@防護点+1"
        name.contains("韋駄天ブーツ") -> "@移動力+5"
        name.contains("正しき信念のリング") -> "@精神抵抗力+2"
        name.contains("信念のリング") -> "@精神抵抗力+1"
        else -> ""
    }

    // ==================== 売却・消費ダイアログ（装備解除連動） ====================
    private fun showSellOrUseDialog(entry: OwnedItemEntry) {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        val unitSell = calcSellPrice(entry.unitPrice, shop)
        val equippedCount = countCurrentlyEquipped(sheet, entry)
        var qty = 1

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }

        val tvQty = TextView(this).apply {
            text = "1 個"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(36))
        }

        val tvInfo = TextView(this).apply {
            textSize = 12f
            setPadding(0, dp(8), 0, dp(4))
        }

        fun updateSellText() {
            tvQty.text = "$qty / ${entry.quantity} 個"
            val totalGain = unitSell * qty
            val remainQty = entry.quantity - qty
            val unequipWarn = if (equippedCount > 0 && remainQty < equippedCount) {
                "\n⚠ 現在装備中（${equippedCount}個）のため、売却すると超過分の装備が自動的に外れます。"
            } else {
                ""
            }
            tvInfo.text = "買取単価: ${fmtNum(unitSell)} G × $qty = +${fmtNum(totalGain)} G\n売却後所持金: ${fmtNum(sheet.money + totalGain)} G$unequipWarn"
            tvInfo.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (unequipWarn.isNotEmpty()) R.color.accent_amber else R.color.accent_green
                )
            )
        }

        val stepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun makeStep(lbl: String, delta: Int): TextView = TextView(this).apply {
            text = lbl
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_primary))
            setBackgroundResource(R.drawable.bg_stepper_btn)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(36)).apply { marginEnd = dp(4) }
            setOnClickListener {
                qty = (qty + delta).coerceIn(1, entry.quantity)
                updateSellText()
            }
        }
        stepRow.addView(TextView(this).apply {
            text = "数量:"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        stepRow.addView(makeStep("－", -1))
        stepRow.addView(tvQty)
        stepRow.addView(makeStep("＋", 1))
        root.addView(stepRow)
        root.addView(tvInfo)
        updateSellText()

        val hasLocalShop = currentShopFacility() != null
        val isCoarseUnsellable = !hasLocalShop || entry.name.startsWith("粗製のマテリアルカード") || entry.subCategory.contains("売却不可")
        val builder = AlertDialog.Builder(this)
            .setTitle("所持品: ${entry.name}${if (!hasLocalShop) "［現在地に店舗なし］" else if (isCoarseUnsellable) "［売却不可］" else ""}")
            .setView(root)
            .setNegativeButton("キャンセル", null)
        if (!isCoarseUnsellable) {
            builder.setPositiveButton("売却する") { _, _ ->
                removeOwnedItemAndSyncEquip(entry, qty, gainGold = unitSell * qty, actionLabel = "売却")
            }
        }

        if (isCoarseUnsellable || entry.kind in setOf("potion", "ammo", "gear", "skill_item", "consumable")) {
            builder.setNeutralButton("消費・破棄(0G)") { _, _ ->
                removeOwnedItemAndSyncEquip(entry, qty, gainGold = 0, actionLabel = "消費")
            }
        }
        builder.show()
    }

    private fun removeOwnedItemAndSyncEquip(entry: OwnedItemEntry, removeQty: Int, gainGold: Int, actionLabel: String) {
        val sheet = activeSheet()
        val inv = sheet.ownedInventory.toMutableList()
        val idx = inv.indexOfFirst { it.itemId == entry.itemId && it.name == entry.name }
        if (idx < 0) return

        val remainQty = (inv[idx].quantity - removeQty).coerceAtLeast(0)
        if (remainQty <= 0) {
            inv.removeAt(idx)
        } else {
            inv[idx] = inv[idx].copy(quantity = remainQty)
        }

        // 残り所持数を超えて装備していた場合は自動的に装備解除
        var weapons = sheet.weapons.toMutableList()
        var armors = sheet.armors.toMutableList()
        var accs = sheet.accessories.toMutableList()

        if (entry.kind == "weapon") {
            if (remainQty == 0) {
                weapons.removeAll { it.name == entry.name }
                if (weapons.isEmpty()) {
                    weapons.add(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
                }
            } else {
                // 同一用法で残り本数を超えているカードを外す
                val usageCounts = mutableMapOf<String, Int>()
                weapons = weapons.filter { w ->
                    if (w.name != entry.name) {
                        true
                    } else {
                        val c = (usageCounts[w.usage] ?: 0) + 1
                        usageCounts[w.usage] = c
                        c <= remainQty
                    }
                }.toMutableList()
            }
        } else if (entry.kind == "armor" || entry.kind == "shield") {
            var kept = 0
            armors = armors.map { a ->
                if (a.name == entry.name) {
                    if (kept < remainQty) {
                        kept++
                        a
                    } else {
                        a.copy(name = "", reqStr = 0, evaMod = 0, defPoint = 0, note = "", isDedicated = false)
                    }
                } else {
                    a
                }
            }.toMutableList()
        }

        var keptAcc = 0
        accs = accs.map { ac ->
            if (ac.name == entry.name) {
                if (keptAcc < remainQty) {
                    keptAcc++
                    ac
                } else {
                    AccessoryEntry(slot = ac.slot, isSubSlot = ac.isSubSlot)
                }
            } else {
                ac
            }
        }.toMutableList()

        val shopLabelSell = currentShopFacility()?.name ?: "ショップ"
        val baseUpdated = if (gainGold != 0) {
            sheet.withAppendedAssetLog(
                timestamp = CharacterRepository.nowTimestamp(),
                source = "自動/ショップ売却",
                expDelta = 0,
                moneyDelta = gainGold,
                reason = "「${entry.name}」×$removeQty 売却（$shopLabelSell）",
                newMoney = sheet.money + gainGold
            )
        } else sheet
        val updated = baseUpdated.copy(
            money = sheet.money + gainGold,
            ownedInventory = inv,
            weapons = weapons,
            armors = armors,
            accessories = accs
        )
        saveUpdatedSheet(updated)

        val goldNote = if (gainGold > 0) "（+${fmtNum(gainGold)} G）" else ""
        Toast.makeText(this, "「${entry.name}」×$removeQty を${actionLabel}しました$goldNote", Toast.LENGTH_SHORT).show()
    }

    // ==================== キャラ別おすすめ判断レポートダイアログ ====================
    private fun showRecommendationDiagnosisDialog() {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        if (shop == null) {
            Toast.makeText(this, "現在地に店舗がないため店頭おすすめ診断は利用できません", Toast.LENGTH_SHORT).show()
            return
        }
        // 現在の店舗の全取扱商品を対象にフル診断を実行
        val maxRankOrd = Sw25EquipSort.rankOrder(shop?.maxRank ?: "SS")
        val allowedKinds = shop?.allowedKinds ?: emptyList()
        val specialIds = shop?.specialItemIds ?: emptySet()
        val excludeMag = shop?.excludeMagical ?: false
        val fullShopShelf = allCatalogItems.filter { item ->
            val isSpecialHere = item.id in specialIds
            if (!item.isForSale && !isSpecialHere) return@filter false
            if (!isSpecialHere) {
                if (allowedKinds.isNotEmpty() && item.kind !in allowedKinds) return@filter false
                if (item.rank.isNotBlank() && item.rank != "-" && Sw25EquipSort.rankOrder(item.rank) > maxRankOrd) return@filter false
                if (excludeMag && item.isMagical) return@filter false
            }
            true
        }

        val fullDiag = ShopRecommendationEngine.diagnoseAndRecommend(
            sheet = sheet,
            shelfItems = fullShopShelf,
            priceCalc = { calcBuyPrice(it, shop) },
            allWeapons = cachedWeapons,
            allArmors = cachedArmors,
            allAccessories = cachedAccessories,
            isFilteredCategory = false
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }

        val headerText = buildString {
            append("■ 対象: ${sheet.characterName} （所持金: ${fmtNum(sheet.money)} G）\n")
            append("■ ビルド判定: ${fullDiag.roleHeadline}\n\n")
            append("【キャラデータからの不足・強化ポイント分析】\n")
            append(fullDiag.detectedNeeds.joinToString("\n"))
        }

        root.addView(TextView(this).apply {
            text = headerText
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.text_primary))
            setBackgroundResource(R.drawable.bg_stat_cell)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        })

        val recs = fullDiag.recommendations
        if (recs.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "\nこの店舗で現在追加購入が必要な特におすすめの品はありません。"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.accent_green))
            })
        } else {
            root.addView(TextView(this).apply {
                text = "▼ おすすめ候補（タップでそのまま購入画面へ）"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(10), 0, dp(4))
                setTextColor(ContextCompat.getColor(this@ShopActivity, R.color.accent_amber))
            })
            val lv = ListView(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250))
            }
            val labels = recs.map { r ->
                val catLbl = "${Sw25EquipSort.shopKindLabel(r.item.kind)}/${r.item.subCategoryJa}"
                "★[${r.badge}] ${r.item.name} — ${fmtNum(r.buyPrice)} G ($catLbl)\n  ${r.reason}"
            }
            lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
            root.addView(lv)

            val dlg = AlertDialog.Builder(this)
                .setTitle("★ おすすめ装備・アイテム診断")
                .setView(root)
                .setPositiveButton("閉じる", null)
                .create()

            lv.setOnItemClickListener { _, _, pos, _ ->
                val picked = recs.getOrNull(pos)?.item ?: return@setOnItemClickListener
                dlg.dismiss()
                showPurchaseDialog(picked)
            }
            dlg.show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("★ おすすめ装備・アイテム診断")
            .setView(root)
            .setPositiveButton("閉じる", null)
            .show()
    }

    // ==================== 流通する掘り出し物のアビス武具（DX p.156: 定価50%＋カース1つ付与） ====================
    private fun showBargainAbyssWeaponDialog() {
        val shop = currentShopFacility() ?: return
        val sheet = activeSheet()
        val cal = RaxiaWorldRepository.loadCalendar(this)
        val boughtKey = "${RaxiaWorldRepository.KV_BARGAIN_BOUGHT_PREFIX}${shop.id}_${cal.dayStampKey()}"
        if (db.getKv(boughtKey, "") == "1") {
            Toast.makeText(this, "本日の「${shop.name}」の掘り出し物アビス武具は既に購入済みです（宿屋で翌日に進むと再入荷します）", Toast.LENGTH_LONG).show()
            return
        }

        val seed = (shop.id.hashCode().toLong() xor cal.dayStampKey().hashCode().toLong())
        val rng = kotlin.random.Random(seed)
        val candidates = allCatalogItems.filter {
            it.isForSale && it.kind in setOf("weapon", "armor", "shield") &&
                it.rank in setOf("B", "A") && it.basePrice in 200..8000
        }
        if (candidates.isEmpty()) return

        val picks = (1..3).map {
            val item = candidates[rng.nextInt(candidates.size)]
            val curse = ArcaneRelicRaceCatalog.ABYSS_CURSES[rng.nextInt(ArcaneRelicRaceCatalog.ABYSS_CURSES.size)]
            val halfPrice = (calcBuyPrice(item, shop) * 0.5).roundToInt().coerceAtLeast(50)
            Triple(item, curse, halfPrice)
        }

        val labels = picks.map { (item, curse, halfPrice) ->
            "🕳 [${item.rank}] ${item.name}（カース付特価: ${fmtNum(halfPrice)} G / 通常半額）\n  付与カース: ${curse.code}${curse.title}(${curse.timing}) — ${curse.effect}"
        }.toTypedArray()

        StyledChoiceDialog.Builder(this)
            .setTitle("🕳 本日の掘り出し物アビス武具（1日1点限定・半額）")
            .setItems(labels) { _, idx ->
                val (pickedItem, curse, halfPrice) = picks[idx]
                if (sheet.money < halfPrice) {
                    Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(halfPrice)}G）", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val cursedName = "${pickedItem.name}［${curse.title.replace("「", "").replace("」", "")}］"
                val inv = sheet.ownedInventory.toMutableList()
                inv.add(
                    OwnedItemEntry(
                        itemId = "${pickedItem.id}_cursed_${curse.code}",
                        name = cursedName,
                        kind = pickedItem.kind,
                        subCategory = pickedItem.subCategoryJa,
                        unitPrice = halfPrice,
                        quantity = 1
                    )
                )
                var updated = sheet.withAppendedAssetLog(
                    timestamp = CharacterRepository.nowTimestamp(),
                    source = "自動/掘り出し物購入",
                    moneyDelta = -halfPrice,
                    reason = "掘り出し物アビス武具「$cursedName」購入（${shop.name}）",
                    newMoney = sheet.money - halfPrice
                ).copy(ownedInventory = inv)

                if (pickedItem.kind == "weapon") {
                    val mw = cachedWeapons.firstOrNull { it.id == pickedItem.id }
                    if (mw != null) {
                        val wEntry = WeaponEntry(
                            name = cursedName,
                            usage = mw.usage,
                            reqStr = mw.reqStr + (if (curse.code == "2-1") 2 else 0),
                            hitMod = mw.hit + 1,
                            k = mw.k,
                            critical = mw.c,
                            extraDb = mw.db,
                            category = mw.displayCategory,
                            note = "[アビス強化:命中+1] ${curse.formattedTraitTag()}"
                        )
                        updated = updated.copy(weapons = updated.weapons + wEntry)
                    }
                } else {
                    val ma = cachedArmors.firstOrNull { it.id == pickedItem.id }
                    if (ma != null) {
                        val aEntry = ArmorEntry(
                            name = cursedName,
                            category = ma.displayCategory,
                            reqStr = ma.reqStr + (if (curse.code == "2-1") 2 else 0),
                            evaMod = ma.eva,
                            defPoint = ma.def + 1,
                            note = "[アビス強化:防護+1] ${curse.formattedTraitTag()}",
                            equipped = false
                        )
                        updated = updated.copy(armors = updated.armors + aEntry)
                    }
                }

                db.setKv(boughtKey, "1")
                saveUpdatedSheet(updated)
                Toast.makeText(this, "🕳 掘り出し物「$cursedName」を ${fmtNum(halfPrice)} G で入手しました！", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    // ==================== MODパック管理ダイアログ ====================
    private fun showModPackManagerDialog() {
        val packs = db.listDataPacks()
        val lines = packs.map {
            val tag = if (it.isMaster) "[標準]" else "[MOD]"
            "$tag ${it.name} v${it.version} (${it.packId})"
        }
        val msg = lines.joinToString("\n") +
            "\n\n※JSON形式のMODパックを読み込むことで、オリジナル武器・防具・装飾品・消耗品・新しい街や地域限定ショップを自由に追加できます。"

        AlertDialog.Builder(this)
            .setTitle("MOD・拡張データパック管理 (${packs.size}件)")
            .setMessage(msg)
            .setPositiveButton("MOD JSONを追加") { _, _ ->
                importModLauncher.launch(arrayOf("application/json", "text/*"))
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
                            reloadCatalogAndRegions()
                            Toast.makeText(this, "MOD「${custom[idx].name}」を削除しました", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("キャンセル", null)
                        .show()
                }
            }
            .show()
    }

    private fun sectionKeyForBuyPosition(position: Int): String {
        if (position < pinnedRecommendedCount) return "RECOMMENDED"
        if (position < pinnedRecommendedCount + pinnedSpecialtyCount) return "REGIONAL_SPECIALTY"
        val item = displayedBuyItems.getOrNull(position) ?: return ""
        val sortMode = sortOptions.getOrNull(spSort.selectedItemPosition)?.first ?: "cat_price_asc"
        if (sortMode == "flat_price_asc") return "FLAT_ALL"
        return "${item.kind}::${item.subCategoryJa}"
    }

    private fun sectionTitleForBuyPosition(position: Int, sheetName: String): String {
        if (position < pinnedRecommendedCount) {
            return "★ 「$sheetName」へのおすすめ品（キャラデータ自動判定・${pinnedRecommendedCount}件）"
        }
        if (position < pinnedRecommendedCount + pinnedSpecialtyCount) {
            val regName = regions.getOrNull(spRegion.selectedItemPosition)?.name?.substringBefore("（") ?: "この地域"
            return "🌟 ${regName}の地域特産・限定入荷ラインナップ（値段順・${pinnedSpecialtyCount}件）"
        }
        val item = displayedBuyItems.getOrNull(position) ?: return ""
        val sortMode = sortOptions.getOrNull(spSort.selectedItemPosition)?.first ?: "cat_price_asc"
        if (sortMode == "flat_price_asc") {
            return "■ 商品一覧（全カテゴリ横断・値段順）"
        }
        val kindLbl = Sw25EquipSort.shopKindLabel(item.kind)
        return if (item.subCategoryJa.isBlank() || item.subCategoryJa == kindLbl) {
            "■ $kindLbl"
        } else {
            "■ $kindLbl ／ ${item.subCategoryJa}"
        }
    }

    // ==================== 商品・所持品リスト描画 Adapter ====================
    private inner class ShopListAdapter : BaseAdapter() {
        override fun getCount(): Int =
            if (isSellMode) displayedOwnedItems.size else displayedBuyItems.size

        override fun getItem(position: Int): Any =
            if (isSellMode) displayedOwnedItems[position] else displayedBuyItems[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val holder: RowHolder
            val outerView: LinearLayout
            if (convertView == null) {
                outerView = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.VERTICAL
                }
                val tvSectionHeader = TextView(this@ShopActivity).apply {
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setBackgroundResource(R.drawable.bg_result_panel)
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(4)
                        bottomMargin = dp(3)
                    }
                }

                val cardRow = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_stat_cell)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                val leftCol = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                val tvTitle = TextView(this@ShopActivity).apply {
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                }
                val tvRecReason = TextView(this@ShopActivity).apply {
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, dp(2), 0, 0)
                }
                val tvSub = TextView(this@ShopActivity).apply {
                    textSize = 11f
                    setPadding(0, dp(2), 0, 0)
                }
                val tvDesc = TextView(this@ShopActivity).apply {
                    textSize = 10.5f
                    maxLines = 2
                    setPadding(0, dp(2), 0, 0)
                }
                leftCol.addView(tvTitle)
                leftCol.addView(tvRecReason)
                leftCol.addView(tvSub)
                leftCol.addView(tvDesc)

                val rightCol = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                }
                val tvPrice = TextView(this@ShopActivity).apply {
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                }
                val tvStock = TextView(this@ShopActivity).apply {
                    textSize = 10.5f
                    setPadding(0, dp(2), 0, dp(3))
                }
                val tvActionBadge = TextView(this@ShopActivity).apply {
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_stepper_btn)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                }
                rightCol.addView(tvPrice)
                rightCol.addView(tvStock)
                rightCol.addView(tvActionBadge)

                cardRow.addView(leftCol)
                cardRow.addView(rightCol)

                outerView.addView(tvSectionHeader)
                outerView.addView(cardRow)
                holder = RowHolder(tvSectionHeader, tvTitle, tvRecReason, tvSub, tvDesc, tvPrice, tvStock, tvActionBadge)
                outerView.tag = holder
            } else {
                outerView = convertView as LinearLayout
                holder = outerView.tag as RowHolder
            }

            val colorPrimary = ContextCompat.getColor(this@ShopActivity, R.color.text_primary)
            val colorSecondary = ContextCompat.getColor(this@ShopActivity, R.color.text_secondary)
            val colorAmber = ContextCompat.getColor(this@ShopActivity, R.color.accent_amber)
            val colorGreen = ContextCompat.getColor(this@ShopActivity, R.color.accent_green)
            val colorBlue = ContextCompat.getColor(this@ShopActivity, R.color.accent_blue)
            val colorRed = ContextCompat.getColor(this@ShopActivity, R.color.accent_red)

            val sheet = activeSheet()
            val shop = currentShopFacility()

            if (isSellMode) {
                holder.tvSectionHeader.visibility = View.GONE
                holder.tvRecReason.visibility = View.GONE

                val owned = displayedOwnedItems[position]
                val eqCount = countCurrentlyEquipped(sheet, owned)
                val unitSell = calcSellPrice(owned.unitPrice, shop)

                holder.tvTitle.text = "${owned.name}  ×${owned.quantity}"
                holder.tvTitle.setTextColor(colorPrimary)
                holder.tvSub.text = "区分: ${owned.subCategory.ifBlank { owned.kind }}  |  購入基準単価: ${fmtNum(owned.unitPrice)} G"
                holder.tvSub.setTextColor(colorSecondary)
                if (eqCount > 0) {
                    holder.tvDesc.visibility = View.VISIBLE
                    holder.tvDesc.text = "★現在装備中 (${eqCount}個)"
                    holder.tvDesc.setTextColor(colorGreen)
                } else {
                    holder.tvDesc.visibility = View.GONE
                }
                holder.tvPrice.text = "買取 ${fmtNum(unitSell)} G"
                holder.tvPrice.setTextColor(colorAmber)
                holder.tvStock.text = "所持数: ${owned.quantity}"
                holder.tvStock.setTextColor(colorSecondary)
                holder.tvActionBadge.text = "売却/使用"
                holder.tvActionBadge.setTextColor(colorAmber)
            } else {
                val curSecKey = sectionKeyForBuyPosition(position)
                val prevSecKey = if (position > 0) sectionKeyForBuyPosition(position - 1) else ""
                val isRecRow = position < pinnedRecommendedCount
                if (position == 0 || curSecKey != prevSecKey) {
                    holder.tvSectionHeader.visibility = View.VISIBLE
                    holder.tvSectionHeader.text = sectionTitleForBuyPosition(position, sheet.characterName)
                    holder.tvSectionHeader.setTextColor(if (isRecRow) colorAmber else colorBlue)
                } else {
                    holder.tvSectionHeader.visibility = View.GONE
                }

                val item = displayedBuyItems[position]
                val buyPrice = calcBuyPrice(item, shop)
                val ownedQty = countOwnedOfItem(sheet, item)
                val canAfford = sheet.money >= buyPrice
                val rec = if (isRecRow) activeRecommendationMap[item.id] else null

                val recPrefix = if (rec != null) "★[${rec.badge}] " else ""
                val rankBadge = if (item.rank.isNotBlank() && item.rank != "-") "[${item.rank}] " else ""
                val magBadge = if (item.isMagical) " ◆魔" else ""
                val specBadge = if (item.isRegionalSpecialty || (shop != null && item.id in shop.specialItemIds)) " 🌟[特産]" else ""
                val modBadge = if (item.isModItem) " [MOD]" else ""
                holder.tvTitle.text = "$recPrefix$rankBadge${item.name}$magBadge$specBadge$modBadge"
                holder.tvTitle.setTextColor(
                    when {
                        rec != null && canAfford -> colorAmber
                        canAfford -> colorPrimary
                        else -> colorSecondary
                    }
                )

                if (rec != null) {
                    holder.tvRecReason.visibility = View.VISIBLE
                    holder.tvRecReason.text = "↳ ${rec.reason}"
                    holder.tvRecReason.setTextColor(if (rec.affordable) colorGreen else colorAmber)
                } else {
                    holder.tvRecReason.visibility = View.GONE
                }

                val eqEval = evaluateShopItemEquipStatus(sheet, item)
                val catPrefix = if (isRecRow) "[${Sw25EquipSort.shopKindLabel(item.kind)}/${item.subCategoryJa}] " else ""
                val statusSuffix = when {
                    eqEval.badgeNote != null -> "\n${eqEval.badgeNote}"
                    else -> ""
                }
                holder.tvSub.text = catPrefix + item.statsSummary + statusSuffix
                holder.tvSub.setTextColor(
                    when {
                        eqEval.isHardBlock -> colorRed
                        eqEval.badgeNote?.startsWith("⚠") == true -> colorAmber
                        else -> colorBlue
                    }
                )

                if (item.description.isNotBlank()) {
                    holder.tvDesc.visibility = View.VISIBLE
                    holder.tvDesc.text = item.description
                    holder.tvDesc.setTextColor(colorSecondary)
                } else {
                    holder.tvDesc.visibility = View.GONE
                }

                holder.tvPrice.text = "${fmtNum(buyPrice)} G"
                holder.tvPrice.setTextColor(if (canAfford) colorAmber else colorRed)

                if (ownedQty > 0) {
                    holder.tvStock.text = "所持済: $ownedQty"
                    holder.tvStock.setTextColor(colorGreen)
                } else {
                    holder.tvStock.text = "未所持"
                    holder.tvStock.setTextColor(colorSecondary)
                }

                holder.tvActionBadge.text = when {
                    rec != null && canAfford -> "★購入"
                    canAfford -> "購入"
                    else -> "資金不足"
                }
                holder.tvActionBadge.setTextColor(if (canAfford) colorGreen else colorSecondary)
            }

            return outerView
        }
    }

    private data class RowHolder(
        val tvSectionHeader: TextView,
        val tvTitle: TextView,
        val tvRecReason: TextView,
        val tvSub: TextView,
        val tvDesc: TextView,
        val tvPrice: TextView,
        val tvStock: TextView,
        val tvActionBadge: TextView
    )
}
