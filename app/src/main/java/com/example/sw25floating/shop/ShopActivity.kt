package com.example.sw25floating.shop

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.AccessoryEntry
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.HonorItemEntry
import com.example.sw25floating.character.MartialSchoolCatalog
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
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

class ShopActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CHAR_ID = "extra_char_id"
        const val EXTRA_INITIAL_KIND = "extra_initial_kind"
        const val EXTRA_INITIAL_SUB_CATEGORY = "extra_initial_sub_category"
        const val EXTRA_REGION_ID = "extra_region_id"
        const val EXTRA_FACILITY_ID = "extra_facility_id"

        private const val FILTER_ALL = ""
        private const val FILTER_RECOMMENDED = "__rec__"
        private const val FILTER_SPECIALTY = "__spec__"
        private const val FILTER_MOUNT = "mount"
        private const val FILTER_MATERIAL = "golem_material"

        private const val SELL_FILTER_ALL = "all"
        private const val SELL_FILTER_EQUIPPED = "equipped"
        private const val SELL_FILTER_GEAR_EQUIP = "equip_kind"
        private const val SELL_FILTER_CONSUMABLE = "consumable"
    }

    private lateinit var db: Sw25Database

    private lateinit var tvShopTitle: TextView
    private lateinit var tvShopRegionSub: TextView
    private lateinit var hsvFacilities: HorizontalScrollView
    private lateinit var containerFacilityPills: LinearLayout
    private lateinit var containerRatePills: LinearLayout
    private lateinit var tvFacilityInfo: TextView
    private lateinit var hsvCharacters: HorizontalScrollView
    private lateinit var containerCharStrip: LinearLayout
    private lateinit var btnCharAll: TextView
    private lateinit var tvMoney: TextView
    private lateinit var tabBuy: TextView
    private lateinit var tabSell: TextView
    private lateinit var layoutFilters: LinearLayout
    private lateinit var containerCategoryChips: LinearLayout
    private lateinit var hsvSubCats: HorizontalScrollView
    private lateinit var containerSubCatChips: LinearLayout
    private lateinit var etSearch: EditText
    private lateinit var btnSearchClear: TextView
    private lateinit var chipAffordable: TextView
    private lateinit var chipSort: TextView
    private lateinit var btnRecommendInfo: TextView
    private lateinit var btnBargainAbyss: Button
    private lateinit var tvListHeader: TextView
    private lateinit var lvItems: ListView

    private var characters: List<CharacterSheet> = emptyList()
    private var activeCharId: String = ""

    private var currentRegion: WorldRegion? = null
    private var regionShops: List<WorldFacility> = emptyList()
    private var selectedShopIndex: Int = 0

    private var allCatalogItems: List<MasterShopItem> = emptyList()
    private var cachedWeapons: List<MasterWeapon> = emptyList()
    private var cachedArmors: List<MasterArmor> = emptyList()
    private var cachedAccessories: List<MasterAccessory> = emptyList()

    private var isSellMode: Boolean = false
    private var selectedBuyCategory: String = FILTER_ALL
    private var selectedSubCategory: String = "すべて"
    private var selectedSellFilter: String = SELL_FILTER_ALL
    private var onlyAffordable: Boolean = false
    private var selectedSortIndex: Int = 0

    private var displayedBuyItems: List<MasterShopItem> = emptyList()
    private var displayedOwnedItems: List<OwnedItemEntry> = emptyList()
    private var activeRecommendationMap: Map<String, ShopRecommendationEngine.ItemRecommendation> = emptyMap()
    private var pinnedRecommendedCount: Int = 0
    private var pinnedSpecialtyCount: Int = 0
    private var latestDiagnosis: ShopRecommendationEngine.CharacterDiagnosis? = null
    private lateinit var listAdapter: ShopListAdapter

    private data class CategoryChipDef(val key: String, val icon: String, val label: String)

    private val buyCategoryDefs = listOf(
        CategoryChipDef(FILTER_ALL, "🏪", "すべて"),
        CategoryChipDef(FILTER_RECOMMENDED, "★", "おすすめ"),
        CategoryChipDef(FILTER_SPECIALTY, "🌟", "地域特産"),
        CategoryChipDef("weapon", "⚔", "武器"),
        CategoryChipDef("armor", "🛡", "鎧"),
        CategoryChipDef("shield", "🔰", "盾"),
        CategoryChipDef("accessory", "💍", "装飾品"),
        CategoryChipDef("potion", "🧪", "薬草・ポーション"),
        CategoryChipDef("ammo", "🏹", "矢弾"),
        CategoryChipDef("skill_item", "💎", "魔晶石・技能"),
        CategoryChipDef(FILTER_MATERIAL, "🗿", "素材・強化"),
        CategoryChipDef(FILTER_MOUNT, "🐎", "騎獣・装備"),
        CategoryChipDef("gear", "🎒", "冒険道具")
    )

    private val sellFilterDefs = listOf(
        CategoryChipDef(SELL_FILTER_ALL, "🎒", "すべて"),
        CategoryChipDef(SELL_FILTER_EQUIPPED, "★", "装備中"),
        CategoryChipDef(SELL_FILTER_GEAR_EQUIP, "⚔", "武具・装飾"),
        CategoryChipDef(SELL_FILTER_CONSUMABLE, "🧪", "消耗品・道具")
    )

    private val sortOptions = listOf(
        Triple("cat_price_asc", "安い順", "カテゴリ別・値段の安い順"),
        Triple("cat_price_desc", "高い順", "カテゴリ別・値段の高い順"),
        Triple("flat_price_asc", "全横断安順", "全カテゴリ横断・値段の安い順"),
        Triple("cat_rank_name", "ランク順", "カテゴリ別・ランク＆五十音順")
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

        val rawInitKind = intent.getStringExtra(EXTRA_INITIAL_KIND).orEmpty().trim()
        val normalizedInitKind = when (rawInitKind) {
            "mount_equip", "rider" -> FILTER_MOUNT
            "material", "golem" -> FILTER_MATERIAL
            else -> rawInitKind
        }
        if (buyCategoryDefs.any { it.key == normalizedInitKind }) {
            selectedBuyCategory = normalizedInitKind
        }
        val initialSub = intent.getStringExtra(EXTRA_INITIAL_SUB_CATEGORY).orEmpty().trim()
        if (initialSub.isNotEmpty()) {
            selectedSubCategory = initialSub
        }

        listAdapter = ShopListAdapter()
        lvItems.adapter = listAdapter

        setupCharacters(intent.getStringExtra(EXTRA_CHAR_ID).orEmpty())
        reloadCatalogAndRegions()
        setupListeners()
        refreshFilterBarUi()
        refreshList()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun dpF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun makeRoundedDrawable(
        fillHex: String,
        strokeHex: String? = null,
        cornerDp: Float = 10f,
        strokeDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpF(cornerDp)
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) {
            setStroke(dp(strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun makeTopSheetDrawable(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        val r = dpF(20f)
        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        setColor(Color.parseColor("#0B1324"))
        setStroke(dp(1), Color.parseColor("#274060"))
    }

    private fun bindViews() {
        tvShopTitle = findViewById(R.id.tv_shop_title)
        tvShopRegionSub = findViewById(R.id.tv_shop_region_sub)
        hsvFacilities = findViewById(R.id.hsv_shop_facilities)
        containerFacilityPills = findViewById(R.id.container_shop_facility_pills)
        containerRatePills = findViewById(R.id.container_shop_rate_pills)
        tvFacilityInfo = findViewById(R.id.tv_shop_facility_info)
        hsvCharacters = findViewById(R.id.hsv_shop_characters)
        containerCharStrip = findViewById(R.id.container_shop_char_strip)
        btnCharAll = findViewById(R.id.btn_shop_char_all)
        tvMoney = findViewById(R.id.tv_shop_money)
        tabBuy = findViewById(R.id.tab_shop_buy)
        tabSell = findViewById(R.id.tab_shop_sell)
        layoutFilters = findViewById(R.id.layout_shop_filters)
        containerCategoryChips = findViewById(R.id.container_shop_category_chips)
        hsvSubCats = findViewById(R.id.hsv_shop_subcats)
        containerSubCatChips = findViewById(R.id.container_shop_subcat_chips)
        etSearch = findViewById(R.id.et_shop_search)
        btnSearchClear = findViewById(R.id.btn_shop_search_clear)
        chipAffordable = findViewById(R.id.chip_shop_affordable)
        chipSort = findViewById(R.id.chip_shop_sort)
        btnRecommendInfo = findViewById(R.id.btn_shop_recommend_info)
        btnBargainAbyss = findViewById(R.id.btn_shop_bargain_abyss)
        tvListHeader = findViewById(R.id.tv_shop_list_header)
        lvItems = findViewById(R.id.lv_shop_items)
    }

    private fun orderedCharactersForDisplay(all: List<CharacterSheet>): List<CharacterSheet> =
        all.sortedWith(compareByDescending<CharacterSheet> { it.inParty })

    private fun compactCharacterName(raw: String): String {
        val trimmed = raw.trim()
        val beforeFullParen = trimmed.substringBefore("（").trim()
        val base = if (beforeFullParen.length >= 3) beforeFullParen else trimmed.substringBefore("(").trim()
        return base.ifBlank { trimmed }.let {
            if (it.length > 11) it.take(10) + "…" else it
        }
    }

    private fun cleanShopDisplayName(raw: String): String =
        raw.substringBefore("（").trim().ifBlank { raw.trim() }

    /**
     * 冗長な店舗説明や他施設列挙を廃し、その店の特徴がひと目で分かるシンプルな1文に要約する
     */
    private fun simplifyShopDescription(shop: WorldFacility): String {
        val firstSentence = shop.description
            .lineSequence()
            .firstOrNull()
            .orEmpty()
            .substringBefore("。")
            .trim()
        return if (firstSentence.isNotBlank()) firstSentence else "武器・防具・装飾品・冒険道具を取り扱う店舗"
    }

    private fun activeSheet(): CharacterSheet {
        val found = characters.firstOrNull { it.id == activeCharId } ?: characters.firstOrNull()
        if (found != null) return found
        val created = CharacterSheet(characterName = "新規冒険者", money = 1200, inventoryInitialized = true)
        characters = orderedCharactersForDisplay(CharacterRepository.upsert(this, created))
        activeCharId = created.id
        return characters.first()
    }

    private fun saveUpdatedSheet(updated: CharacterSheet) {
        characters = orderedCharactersForDisplay(CharacterRepository.upsert(this, updated))
        activeCharId = updated.id
        PresetRepository.onCharacterSaved(this, updated)
        refreshTopCharacterUi()
        refreshList()
    }

    private fun setupCharacters(preferredCharId: String) {
        var loaded = CharacterRepository.loadAll(this)
        if (loaded.isEmpty()) {
            val starter = CharacterSheet(characterName = "新規冒険者", money = 1200, inventoryInitialized = true)
            loaded = CharacterRepository.upsert(this, starter)
            PresetRepository.onCharacterSaved(this, starter)
        }
        characters = orderedCharactersForDisplay(loaded)
        val linkedId = PresetRepository.getLinkedCharacterId(this)
        val firstPartyId = characters.firstOrNull { it.inParty }?.id.orEmpty()
        activeCharId = when {
            preferredCharId.isNotBlank() && characters.any { it.id == preferredCharId } -> preferredCharId
            firstPartyId.isNotBlank() -> firstPartyId
            linkedId.isNotBlank() && characters.any { it.id == linkedId } -> linkedId
            else -> characters.first().id
        }
        refreshTopCharacterUi()
    }

    private fun switchActiveCharacter(targetId: String) {
        if (targetId == activeCharId || characters.none { it.id == targetId }) return
        activeCharId = targetId
        PresetRepository.switchLinkedCharacter(this, targetId)
        refreshTopCharacterUi()
        refreshFilterBarUi()
        refreshList()
    }

    private fun refreshTopCharacterUi() {
        val sheet = activeSheet()
        val partyTotalGold = characters.filter { it.inParty }.ifEmpty { listOf(sheet) }.sumOf { it.money }
        tvMoney.text = "👤 ${compactCharacterName(sheet.characterName)}: ${fmtNum(sheet.money)} G（総計 ${fmtNum(partyTotalGold)} G）"

        val totalOwnedKinds = sheet.ownedInventory.count { it.quantity > 0 }
        tabSell.text = "💰 売却・所持品 ($totalOwnedKinds)"
        btnCharAll.text = "👥切替(${characters.size})"

        renderCharacterStrip()
    }

    private fun renderCharacterStrip() {
        containerCharStrip.removeAllViews()
        // パーティメンバーを優先し、最大10名まで横スクロールで1タップ即切替
        val stripTargets = characters.take(10)
        for (pc in stripTargets) {
            val selected = pc.id == activeCharId
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = makeRoundedDrawable(
                    fillHex = if (selected) "#163052" else "#0F1829",
                    strokeHex = if (selected) "#FBBF24" else if (pc.inParty) "#2B4468" else "#1E293B",
                    cornerDp = 11f,
                    strokeDp = if (selected) 2 else 1
                )
                setPadding(dp(8), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(46)
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    switchActiveCharacter(pc.id)
                }
            }

            val spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc)
            val avatar = PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = spriteId,
                sizeDp = 32,
                bgHex = "#090F1D",
                borderHex = if (selected) "#FBBF24" else "#38BDF8"
            )
            card.addView(avatar)

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(7), 0, 0, 0)
            }

            val nameRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            nameRow.addView(TextView(this).apply {
                text = compactCharacterName(pc.characterName)
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#CBD5E1"))
                maxLines = 1
                isSingleLine = true
            })
            nameRow.addView(TextView(this).apply {
                val standbyMark = if (pc.inParty) "" else "・待"
                text = " Lv.${pc.adventurerLevel()}$standbyMark"
                textSize = 9.8f
                setTextColor(Color.parseColor(if (selected) "#7DD3FC" else "#64748B"))
            })
            col.addView(nameRow)

            col.addView(TextView(this).apply {
                text = "💰 ${fmtNum(pc.money)} G"
                textSize = 10.6f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (selected) "#FBBF24" else "#94A3B8"))
            })

            card.addView(col)
            containerCharStrip.addView(card)
        }
    }

    private fun showCharacterPickerBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeTopSheetDrawable()
            setPadding(dp(14), dp(10), dp(14), dp(16))
        }

        // ハンドル
        root.addView(View(this).apply {
            background = makeRoundedDrawable("#475569", null, 99f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(8)
            }
        })

        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        headRow.addView(TextView(this).apply {
            text = "👥 買い物をするキャラクターを選択（全${characters.size}名）"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(this).apply {
            text = "✕ 閉じる"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = makeRoundedDrawable("#1E293B", "#334155", 99f)
            setPadding(dp(11), dp(5), dp(11), dp(5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val sv = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        for (pc in characters) {
            val selected = pc.id == activeCharId
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = makeRoundedDrawable(
                    fillHex = if (selected) "#173154" else "#111C2E",
                    strokeHex = if (selected) "#FBBF24" else "#243650",
                    cornerDp = 12f,
                    strokeDp = if (selected) 2 else 1
                )
                setPadding(dp(10), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                setOnClickListener {
                    dialog.dismiss()
                    switchActiveCharacter(pc.id)
                }
            }

            row.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = this,
                    spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                    sizeDp = 40,
                    bgHex = "#090F1D",
                    borderHex = if (selected) "#FBBF24" else "#38BDF8"
                )
            )

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                    marginEnd = dp(8)
                }
            }

            val topLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topLine.addView(makeSmallPill(
                text = if (pc.inParty) "出撃中" else "待機",
                bgHex = if (pc.inParty) "#065F46" else "#1E293B",
                fgHex = if (pc.inParty) "#A7F3D0" else "#94A3B8"
            ))
            topLine.addView(TextView(this).apply {
                text = pc.characterName
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(5), 0, 0, 0)
            })
            infoCol.addView(topLine)

            val skSummary = pc.learnedSkillsCompactSummary().ifBlank { "技能未習得" }
            val invCnt = pc.ownedInventory.count { it.quantity > 0 }
            infoCol.addView(TextView(this).apply {
                text = "Lv.${pc.adventurerLevel()} ${pc.race} ｜ $skSummary ｜ 所持${invCnt}種"
                textSize = 10.6f
                setTextColor(Color.parseColor("#94A3B8"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(infoCol)

            val goldCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
            }
            goldCol.addView(TextView(this).apply {
                text = "${fmtNum(pc.money)} G"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FBBF24"))
            })
            goldCol.addView(TextView(this).apply {
                text = if (selected) "● 選択中" else "切替 ›"
                textSize = 10.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (selected) "#FDE68A" else "#38BDF8"))
            })
            row.addView(goldCol)

            listCol.addView(row)
        }

        sv.addView(listCol)
        root.addView(sv)
        showExpandedBottomSheet(dialog, root)
    }

    private fun reloadCatalogAndRegions() {
        allCatalogItems = db.loadShopCatalogItems()
        cachedWeapons = db.searchWeapons(limit = 600)
        cachedArmors = db.searchArmors(limit = 300)
        cachedAccessories = db.loadAccessories()

        val allUnlocked = db.loadWorldRegions().filter { it.unlocked }
        if (allUnlocked.isEmpty()) return

        // 現在パーティが滞在している地域の店舗にのみ厳密アクセス制限
        val partyRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val requestedRegId = intent.getStringExtra(EXTRA_REGION_ID)?.takeIf { it.isNotBlank() }
            ?.let { db.resolveCanonicalRegionId(it) }
        if (requestedRegId != null && requestedRegId != partyRegId) {
            Toast.makeText(this, "現在滞在している場所の店舗にのみアクセスできます", Toast.LENGTH_SHORT).show()
        }
        currentRegion = allUnlocked.firstOrNull { it.id == partyRegId } ?: allUnlocked.first()

        val prefFac = if (requestedRegId == null || requestedRegId == partyRegId) {
            intent.getStringExtra(EXTRA_FACILITY_ID).orEmpty()
        } else ""

        regionShops = db.loadWorldFacilities(regionId = currentRegion!!.id).filter { it.facilityType == "shop" }
        val foundIdx = if (prefFac.isNotBlank()) regionShops.indexOfFirst { it.id == prefFac } else -1
        selectedShopIndex = if (foundIdx >= 0) foundIdx else 0

        updateFacilityBanner()
    }

    private fun currentShopFacility(): WorldFacility? =
        regionShops.getOrNull(selectedShopIndex) ?: regionShops.firstOrNull()

    private fun makeSmallPill(text: String, bgHex: String, fgHex: String, marginEndDp: Int = 5): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 9.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(fgHex))
            background = makeRoundedDrawable(bgHex, null, 99f)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (marginEndDp > 0) marginEnd = dp(marginEndDp)
            }
        }

    private fun updateFacilityBanner() {
        val reg = currentRegion
        val regShort = reg?.name?.substringBefore("（") ?: "現在地"
        val shop = currentShopFacility()

        tvShopRegionSub.text = if (regionShops.size >= 2) {
            "📍 $regShort ｜ 街の店舗 (${selectedShopIndex + 1}/${regionShops.size})"
        } else {
            "📍 $regShort"
        }

        // 同一拠点に複数店舗がある場合は1タップで切り替えられる店舗ピルを表示
        containerFacilityPills.removeAllViews()
        if (regionShops.size >= 2) {
            hsvFacilities.visibility = View.VISIBLE
            regionShops.forEachIndexed { idx, fac ->
                val sel = idx == selectedShopIndex
                containerFacilityPills.addView(TextView(this).apply {
                    text = "🏪 ${cleanShopDisplayName(fac.name)}"
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#0F172A" else "#CBD5E1"))
                    background = makeRoundedDrawable(
                        fillHex = if (sel) "#38BDF8" else "#152238",
                        strokeHex = if (sel) "#BAE6FD" else "#2A3F5F",
                        cornerDp = 99f
                    )
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        if (selectedShopIndex != idx) {
                            selectedShopIndex = idx
                            updateFacilityBanner()
                            refreshFilterBarUi()
                            refreshList()
                        }
                    }
                })
            }
        } else {
            hsvFacilities.visibility = View.GONE
        }

        containerRatePills.removeAllViews()
        val dailyBargains = RaxiaWorldRepository.evaluateDailyBargainAbyssOffers(
            context = this,
            shop = shop,
            allCatalogItems = allCatalogItems,
            priceCalc = { calcBuyPrice(it, shop) }
        )
        btnBargainAbyss.visibility = if (dailyBargains.isNotEmpty()) View.VISIBLE else View.GONE
        if (dailyBargains.isNotEmpty()) {
            btnBargainAbyss.text = "🕳 掘出入荷(${dailyBargains.size})"
        }

        if (shop == null) {
            tvShopTitle.text = "🏪 営業中の店舗なし"
            containerRatePills.addView(makeSmallPill("売買不可（所持品確認・消費のみ）", "#451A03", "#FDBA74"))
            tvFacilityInfo.text = "現在地には商店がありません。街へ移動すると買い物できます。"
        } else {
            tvShopTitle.text = "🏪 ${cleanShopDisplayName(shop.name)}"
            val buyPct = (shop.priceRate * 100).roundToInt()
            val sellPct = (shop.sellRate * 100).roundToInt()
            val buyBg = if (buyPct < 100) "#064E3B" else if (buyPct > 100) "#451A03" else "#1E293B"
            val buyFg = if (buyPct < 100) "#6EE7B7" else if (buyPct > 100) "#FDBA74" else "#E2E8F0"

            containerRatePills.addView(makeSmallPill("販売 ${buyPct}%", buyBg, buyFg))
            containerRatePills.addView(makeSmallPill("買取 ${sellPct}%", "#1E293B", "#BAE6FD"))
            containerRatePills.addView(makeSmallPill("上限 ${shop.maxRank}", "#1E293B", "#FDE68A"))
            if (shop.specialItemIds.isNotEmpty()) {
                containerRatePills.addView(makeSmallPill("🌟特産${shop.specialItemIds.size}種", "#422006", "#FDE047"))
            }
            if (dailyBargains.isNotEmpty()) {
                containerRatePills.addView(makeSmallPill("🕳掘出物入荷！", "#581C87", "#F3E8FF"))
            }
            if (shop.excludeMagical) {
                containerRatePills.addView(makeSmallPill("非魔法品のみ", "#3B0764", "#E9D5FF", marginEndDp = 0))
            }
            tvFacilityInfo.text = simplifyShopDescription(shop)
        }
    }

    private fun refreshFilterBarUi() {
        // 1. カテゴリチップ（購入モード or 売却モード）
        containerCategoryChips.removeAllViews()
        if (isSellMode) {
            for (def in sellFilterDefs) {
                val sel = selectedSellFilter == def.key
                containerCategoryChips.addView(buildFilterChipView(
                    label = "${def.icon} ${def.label}",
                    selected = sel,
                    accentFill = "#D97706",
                    accentText = "#FFFFFF"
                ) {
                    selectedSellFilter = def.key
                    refreshFilterBarUi()
                    refreshList()
                })
            }
            hsvSubCats.visibility = View.GONE
            chipAffordable.visibility = View.GONE
            chipSort.visibility = View.GONE
            btnRecommendInfo.visibility = View.GONE
        } else {
            val shop = currentShopFacility()
            var selectedCatChipView: View? = null
            for (def in buyCategoryDefs) {
                val sel = selectedBuyCategory == def.key
                val fill = when (def.key) {
                    FILTER_RECOMMENDED -> "#F59E0B"
                    FILTER_SPECIALTY -> "#10B981"
                    FILTER_MOUNT -> "#059669"
                    FILTER_MATERIAL -> "#7C3AED"
                    else -> "#0284C7"
                }
                val fg = if (def.key == FILTER_RECOMMENDED && sel) "#0F172A" else "#FFFFFF"
                val chipView = buildFilterChipView(
                    label = "${def.icon} ${def.label}",
                    selected = sel,
                    accentFill = fill,
                    accentText = fg
                ) {
                    if (selectedBuyCategory != def.key) {
                        selectedBuyCategory = def.key
                        selectedSubCategory = "すべて"
                        refreshFilterBarUi()
                        refreshList()
                    }
                }
                if (sel) selectedCatChipView = chipView
                containerCategoryChips.addView(chipView)
            }

            // 選択されているショップタブが画面外に隠れないよう横スクロール位置を自動センタリング
            val targetCatView = selectedCatChipView
            (containerCategoryChips.parent as? HorizontalScrollView)?.let { catHsv ->
                if (targetCatView != null) {
                    catHsv.post {
                        val scrollX = (targetCatView.left - (catHsv.width - targetCatView.width) / 2).coerceAtLeast(0)
                        catHsv.smoothScrollTo(scrollX, 0)
                    }
                }
            }

            // 2. 小分類チップ（実カテゴリまたは素材・強化タブのときに表示）
            val subList = when (selectedBuyCategory) {
                FILTER_MOUNT -> emptyList()
                FILTER_MATERIAL -> listOf("ゴーレム素材・強化品", "賦術カード・素材")
                else -> {
                    val rk = selectedBuyCategory.takeIf { it.isNotEmpty() && !it.startsWith("__") }.orEmpty()
                    if (rk.isNotEmpty()) Sw25EquipSort.shopSubCategoriesForKind(rk) else emptyList()
                }
            }
            containerSubCatChips.removeAllViews()
            if (subList.size >= 2) {
                hsvSubCats.visibility = View.VISIBLE
                val allSubs = listOf("すべて") + subList
                if (selectedSubCategory !in allSubs) selectedSubCategory = "すべて"
                var selectedSubView: View? = null
                for (sub in allSubs) {
                    val sel = selectedSubCategory == sub
                    val sv = buildSubCatChipView(sub, sel) {
                        selectedSubCategory = sub
                        refreshFilterBarUi()
                        refreshList()
                    }
                    if (sel) selectedSubView = sv
                    containerSubCatChips.addView(sv)
                }
                val targetSub = selectedSubView
                if (targetSub != null) {
                    hsvSubCats.post {
                        val sx = (targetSub.left - (hsvSubCats.width - targetSub.width) / 2).coerceAtLeast(0)
                        hsvSubCats.smoothScrollTo(sx, 0)
                    }
                }
            } else {
                selectedSubCategory = "すべて"
                hsvSubCats.visibility = View.GONE
            }

            // 3. 買える品トグル・ソート・診断ピル
            chipAffordable.visibility = View.VISIBLE
            chipAffordable.background = makeRoundedDrawable(
                fillHex = if (onlyAffordable) "#065F46" else "#152238",
                strokeHex = if (onlyAffordable) "#34D399" else "#2A3F5F",
                cornerDp = 8f
            )
            chipAffordable.setTextColor(Color.parseColor(if (onlyAffordable) "#A7F3D0" else "#CBD5E1"))

            chipSort.visibility = View.VISIBLE
            val sortShort = sortOptions.getOrNull(selectedSortIndex)?.second ?: "安い順"
            chipSort.text = "⇅${sortShort}▾"
            chipSort.background = makeRoundedDrawable("#152238", "#2A3F5F", 8f)

            btnRecommendInfo.visibility = View.VISIBLE
            btnRecommendInfo.background = makeRoundedDrawable("#3B2506", "#F59E0B", 8f)
        }
    }

    private fun buildFilterChipView(
        label: String,
        selected: Boolean,
        accentFill: String,
        accentText: String,
        onClick: () -> Unit
    ): TextView = TextView(this).apply {
        text = label
        textSize = 11.2f
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor(if (selected) accentText else "#CBD5E1"))
        background = makeRoundedDrawable(
            fillHex = if (selected) accentFill else "#131F33",
            strokeHex = if (selected) "#BAE6FD" else "#263A57",
            cornerDp = 99f
        )
        setPadding(dp(11), dp(5), dp(11), dp(5))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(31)
        ).apply { marginEnd = dp(5) }
        setOnClickListener { onClick() }
    }

    private fun buildSubCatChipView(
        label: String,
        selected: Boolean,
        onClick: () -> Unit
    ): TextView = TextView(this).apply {
        text = label
        textSize = 10.4f
        setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor(if (selected) "#0F172A" else "#94A3B8"))
        background = makeRoundedDrawable(
            fillHex = if (selected) "#7DD3FC" else "#0F1829",
            strokeHex = if (selected) "#BAE6FD" else "#1E293B",
            cornerDp = 8f
        )
        setPadding(dp(9), dp(3), dp(9), dp(3))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(26)
        ).apply { marginEnd = dp(5) }
        setOnClickListener { onClick() }
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btn_shop_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_shop_mod).setOnClickListener { showModPackManagerDialog() }
        btnCharAll.setOnClickListener { showCharacterPickerBottomSheet() }
        btnRecommendInfo.setOnClickListener { showRecommendationDiagnosisDialog() }
        btnBargainAbyss.setOnClickListener { showBargainAbyssWeaponDialog() }

        tabBuy.setOnClickListener { switchMode(sell = false) }
        tabSell.setOnClickListener { switchMode(sell = true) }

        chipAffordable.setOnClickListener {
            onlyAffordable = !onlyAffordable
            refreshFilterBarUi()
            refreshList()
        }

        chipSort.setOnClickListener {
            StyledChoiceDialog.show(
                context = this,
                title = "⇅ 商品の並び順を選択",
                options = sortOptions.mapIndexed { idx, (_, shortLbl, detail) ->
                    val mark = if (idx == selectedSortIndex) "● " else "○ "
                    "$mark$shortLbl — $detail"
                }
            ) { pickedIdx ->
                selectedSortIndex = pickedIdx
                refreshFilterBarUi()
                refreshList()
            }
        }

        btnSearchClear.setOnClickListener {
            etSearch.setText("")
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                btnSearchClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                refreshList()
            }
        })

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
            tabSell.setTextColor(Color.WHITE)
            tabBuy.setBackgroundResource(R.drawable.bg_tab_inactive)
            tabBuy.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        } else {
            tabBuy.setBackgroundResource(R.drawable.bg_tab_active)
            tabBuy.setTextColor(Color.WHITE)
            tabSell.setBackgroundResource(R.drawable.bg_tab_inactive)
            tabSell.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
        refreshFilterBarUi()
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
        val query = etSearch.text.toString().trim().lowercase()

        if (isSellMode) {
            val rawOwned = sheet.ownedInventory.filter { it.quantity > 0 }
            displayedOwnedItems = rawOwned.filter { entry ->
                val passCat = when (selectedSellFilter) {
                    SELL_FILTER_EQUIPPED -> countCurrentlyEquipped(sheet, entry) > 0
                    SELL_FILTER_GEAR_EQUIP -> entry.kind in setOf("weapon", "armor", "shield", "accessory")
                    SELL_FILTER_CONSUMABLE -> entry.kind !in setOf("weapon", "armor", "shield", "accessory")
                    else -> true
                }
                val passQuery = query.isEmpty() ||
                    entry.name.lowercase().contains(query) ||
                    entry.subCategory.lowercase().contains(query)
                passCat && passQuery
            }
            tvListHeader.text = if (shop == null) {
                "所持品 ${displayedOwnedItems.size}種（現在地に店舗なし・消費のみ可）"
            } else {
                val sellPct = (shop.sellRate * 100).roundToInt()
                "所持品 ${displayedOwnedItems.size}種（買取 ${sellPct}% ｜ タップで売却・消費）"
            }
            listAdapter.notifyDataSetChanged()
            return
        }

        if (shop == null) {
            displayedBuyItems = emptyList()
            pinnedRecommendedCount = 0
            pinnedSpecialtyCount = 0
            activeRecommendationMap = emptyMap()
            tvListHeader.text = "現在地に営業中の店舗がありません（所持品タブで確認・消費は可能）"
            listAdapter.notifyDataSetChanged()
            return
        }

        val maxRankOrd = Sw25EquipSort.rankOrder(shop.maxRank)
        val allowedKinds = shop.allowedKinds
        val specialIds = shop.specialItemIds
        val excludeMag = shop.excludeMagical

        val onlyRecChip = selectedBuyCategory == FILTER_RECOMMENDED
        val onlySpecialtyChip = selectedBuyCategory == FILTER_SPECIALTY
        val onlyMountChip = selectedBuyCategory == FILTER_MOUNT
        val onlyMaterialChip = selectedBuyCategory == FILTER_MATERIAL
        val selectedRealKind = when {
            onlyMountChip || onlyMaterialChip -> ""
            selectedBuyCategory.isNotEmpty() && !selectedBuyCategory.startsWith("__") -> selectedBuyCategory
            else -> ""
        }

        val curRegId = currentRegion?.id ?: RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val shelfBase = allCatalogItems.filter { item ->
            if (item.name.startsWith("粗製のマテリアルカード")) return@filter false
            val isLocalSchoolItem = item.requiredSchoolId.isNotEmpty() &&
                item.basePrice > 0 &&
                MartialSchoolCatalog.isSchoolIdAvailableInRegion(db, item.requiredSchoolId, curRegId)
            // 流派専用装備はその流派の伝授地域以外のショップには一切並ばない
            if (item.requiredSchoolId.isNotEmpty() && !isLocalSchoolItem) return@filter false

            val isSpecialHere = item.id in specialIds || isLocalSchoolItem
            val onShelf = item.isForSale || isSpecialHere
            if (!onShelf) return@filter false
            if (onlySpecialtyChip && !isSpecialHere && !item.isRegionalSpecialty) return@filter false

            if (!isSpecialHere) {
                if (allowedKinds.isNotEmpty() && item.kind !in allowedKinds) return@filter false
                if (item.rank.isNotBlank() && item.rank != "-" && Sw25EquipSort.rankOrder(item.rank) > maxRankOrd) {
                    return@filter false
                }
                if (excludeMag && item.isMagical) return@filter false
            }

            if (onlyMountChip && item.subCategoryJa != "騎獣・動物関連") return@filter false
            if (onlyMaterialChip && item.subCategoryJa !in setOf("ゴーレム素材・強化品", "賦術カード・素材")) return@filter false
            if (selectedRealKind.isNotEmpty() && item.kind != selectedRealKind) return@filter false
            if (selectedSubCategory != "すべて" && item.subCategoryJa != selectedSubCategory) return@filter false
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

        val sortMode = sortOptions.getOrNull(selectedSortIndex)?.first ?: "cat_price_asc"
        val priceFn: (MasterShopItem) -> Int = { calcBuyPrice(it, shop) }
        val sortedRegular = when (sortMode) {
            "cat_price_desc" -> shelfBase.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = true, priceDescending = true)
            )
            "flat_price_asc" -> shelfBase.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = false, priceDescending = false)
            )
            "cat_rank_name" -> shelfBase.sortedWith(Sw25EquipSort.buildShopCategoryRankComparator())
            else -> shelfBase.sortedWith(
                Sw25EquipSort.buildShopPriceComparator(priceFn, groupByCategoryAndSub = true, priceDescending = false)
            )
        }

        val recCandidateShelf = sortedRegular.filter {
            it.requiredSchoolId.isEmpty() || MartialSchoolCatalog.isEnrolledInSchoolId(db, sheet, it.requiredSchoolId)
        }
        val diagnosis = ShopRecommendationEngine.diagnoseAndRecommend(
            sheet = sheet,
            shelfItems = recCandidateShelf,
            priceCalc = priceFn,
            allWeapons = cachedWeapons,
            allArmors = cachedArmors,
            allAccessories = cachedAccessories,
            isFilteredCategory = selectedRealKind.isNotEmpty() || onlyMountChip || onlyMaterialChip
        )
        latestDiagnosis = diagnosis
        val recs = diagnosis.recommendations
        val recIds = recs.map { it.item.id }.toSet()
        activeRecommendationMap = recs.associateBy { it.item.id }

        if (onlyRecChip) {
            pinnedRecommendedCount = recs.size
            pinnedSpecialtyCount = 0
            displayedBuyItems = recs.map { it.item }
            tvListHeader.text = "★ ${compactCharacterName(sheet.characterName)}へのおすすめ ${recs.size}件"
            listAdapter.notifyDataSetChanged()
            return
        }

        if (onlySpecialtyChip) {
            pinnedRecommendedCount = 0
            pinnedSpecialtyCount = sortedRegular.size
            displayedBuyItems = sortedRegular.sortedBy { priceFn(it) }
            tvListHeader.text = "🌟 この街の地域特産・限定品 ${displayedBuyItems.size}件"
            listAdapter.notifyDataSetChanged()
            return
        }

        val pinnedTop = recs.map { it.item }
        val specialtyPinned = if (query.isEmpty() && selectedRealKind.isEmpty() && specialIds.isNotEmpty()) {
            sortedRegular
                .filter { (it.id in specialIds || it.isRegionalSpecialty) && it.id !in recIds }
                .sortedBy { priceFn(it) }
        } else {
            emptyList()
        }
        val bodyItems = if (query.isEmpty()) {
            sortedRegular.filter { it.id !in recIds && it !in specialtyPinned }
        } else {
            sortedRegular.filter { it.id !in recIds }
        }
        pinnedRecommendedCount = pinnedTop.size
        pinnedSpecialtyCount = specialtyPinned.size
        displayedBuyItems = pinnedTop + specialtyPinned + bodyItems

        val parts = mutableListOf<String>()
        if (pinnedRecommendedCount > 0) parts.add("★おすすめ${pinnedRecommendedCount}")
        if (pinnedSpecialtyCount > 0) parts.add("🌟特産${pinnedSpecialtyCount}")
        parts.add("店頭${sortedRegular.size}点")
        tvListHeader.text = parts.joinToString(" ｜ ")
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
                    ShopEquipEvaluation(true, true, badgeNote = if (skName.isNotEmpty()) "✓装備可($skName)" else "✓装備可")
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
                    ShopEquipEvaluation(true, true, badgeNote = magWarn?.let { "⚠ $it" } ?: "✓装備可", isHardBlock = false)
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
                    ShopEquipEvaluation(true, false, badgeNote = "⛔ ${firstErr ?: "装備条件未達"}", isHardBlock = true)
                }
            }
        }
    }

    private fun resolveCategoryVisual(kind: String): Triple<String, String, String> = when (kind) {
        "weapon" -> Triple("⚔", "#2A1219", "#FB7185")
        "armor" -> Triple("🛡", "#171C3A", "#818CF8")
        "shield" -> Triple("🔰", "#0F292E", "#2DD4BF")
        "accessory" -> Triple("💍", "#281442", "#C084FC")
        "potion" -> Triple("🧪", "#092E22", "#34D399")
        "ammo" -> Triple("🏹", "#331D0B", "#FBBF24")
        "skill_item" -> Triple("💎", "#0B293C", "#38BDF8")
        else -> Triple("🎒", "#182336", "#94A3B8")
    }

    private fun showExpandedBottomSheet(dialog: BottomSheetDialog, content: View) {
        dialog.setContentView(content)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (resources.displayMetrics.heightPixels * 0.84f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }

    // ==================== モダン購入ボトムシート（個数ステッパー＆即装備対応） ====================
    private fun showPurchaseDialog(item: MasterShopItem) {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        val unitBuyPrice = calcBuyPrice(item, shop)
        val ownedNow = countOwnedOfItem(sheet, item)
        var qty = 1

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeTopSheetDrawable()
            setPadding(dp(16), dp(10), dp(16), dp(18))
        }

        root.addView(View(this).apply {
            background = makeRoundedDrawable("#475569", null, 99f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
        })

        // アイテムヘッダー
        val (catIcon, catBg, catAccent) = resolveCategoryVisual(item.kind)
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(this).apply {
            text = catIcon
            textSize = 19f
            gravity = Gravity.CENTER
            background = makeRoundedDrawable(catBg, catAccent, 12f)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) }
        })

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pillRow.addView(makeSmallPill(
            "${Sw25EquipSort.shopKindLabel(item.kind)}/${item.subCategoryJa}".trimEnd('/'),
            catBg,
            catAccent
        ))
        if (item.rank.isNotBlank() && item.rank != "-") {
            pillRow.addView(makeSmallPill("ランク ${item.rank}", "#1E293B", "#FDE68A"))
        }
        if (item.isMagical) {
            pillRow.addView(makeSmallPill("◆魔法の品", "#311042", "#E9D5FF"))
        }
        if (ownedNow > 0) {
            pillRow.addView(makeSmallPill("現在所持 ×$ownedNow", "#064E3B", "#6EE7B7", marginEndDp = 0))
        }
        titleCol.addView(pillRow)

        titleCol.addView(TextView(this).apply {
            text = item.name
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(2), 0, 0)
        })
        headRow.addView(titleCol)

        headRow.addView(TextView(this).apply {
            text = "✕"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            background = makeRoundedDrawable("#1E293B", "#334155", 99f)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val equipStatus = evaluateShopItemEquipStatus(sheet, item)
        val recInfo = activeRecommendationMap[item.id]
        val schoolRequiredId = item.requiredSchoolId
        val enrolledForItem = schoolRequiredId.isEmpty() || MartialSchoolCatalog.isEnrolledInSchoolId(db, sheet, schoolRequiredId)
        val schoolNameLabel = if (schoolRequiredId.isNotEmpty()) MartialSchoolCatalog.schoolNameForId(db, schoolRequiredId) else ""
        if (schoolRequiredId.isNotEmpty()) {
            root.addView(TextView(this).apply {
                text = if (enrolledForItem) {
                    "🥋 流派専用装備【$schoolNameLabel】（入門済 ｜ 購入時に名誉点 ${item.requiredHonorCost}点 必要 / 残名誉:${sheet.remainingHonorPoints()}点）"
                } else {
                    "🔒 流派専用装備【$schoolNameLabel】\n購入するには先にこの地域の道場で【$schoolNameLabel】へ入門する必要があります。"
                }
                textSize = 11.3f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (enrolledForItem) "#DDD6FE" else "#FCA5A5"))
                background = makeRoundedDrawable(if (enrolledForItem) "#2E1065" else "#3F1222", if (enrolledForItem) "#A78BFA" else "#FB7185", 10f)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            })
        }

        if (item.requiredSpoilCount > 0 && item.requiredSpoilName.isNotEmpty()) {
            val partyPool = characters.filter { it.inParty }.ifEmpty { listOf(sheet) }
            val spoilOwned = com.example.sw25floating.character.BurlightCultureCatalog.countPartySpoil(partyPool, item.requiredSpoilName)
            val enoughSpoil = spoilOwned >= item.requiredSpoilCount
            root.addView(TextView(this).apply {
                text = if (enoughSpoil) {
                    "🏆 ブルライト希少特産品（戦利品納品可：〈${item.requiredSpoilName}〉×${item.requiredSpoilCount} 必要 ／ パーティ所持:${spoilOwned}個）"
                } else {
                    "📦 ブルライト希少特産品（納品素材不足：〈${item.requiredSpoilName}〉×${item.requiredSpoilCount} が必要 ／ パーティ所持:${spoilOwned}個）"
                }
                textSize = 11.3f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (enoughSpoil) "#A7F3D0" else "#FDE68A"))
                background = makeRoundedDrawable(if (enoughSpoil) "#064E3B" else "#422006", if (enoughSpoil) "#34D399" else "#F59E0B", 10f)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            })
        }

        if (recInfo != null) {
            root.addView(TextView(this).apply {
                text = "★ おすすめ［${recInfo.badge}］\n${recInfo.reason}"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                background = makeRoundedDrawable("#362207", "#F59E0B", 10f)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            })
        }

        // 性能＆解説ボックス
        val specBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedDrawable("#111C2E", "#22344F", 10f)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        if (item.statsSummary.isNotBlank()) {
            specBox.addView(TextView(this).apply {
                text = item.statsSummary
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#93C5FD"))
            })
        }
        if (item.description.isNotBlank()) {
            specBox.addView(TextView(this).apply {
                text = item.description
                textSize = 11.5f
                setLineSpacing(dpF(2f), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, if (item.statsSummary.isNotBlank()) dp(5) else 0, 0, 0)
            })
        }
        equipStatus.badgeNote?.let { note ->
            specBox.addView(TextView(this).apply {
                text = if (equipStatus.isHardBlock) {
                    "$note（購入して所持品に保管することは可能です）"
                } else {
                    note
                }
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (equipStatus.isHardBlock) "#FB7185" else "#6EE7B7"))
                setPadding(0, dp(6), 0, 0)
            })
        }
        root.addView(specBox)

        // 個数ステッパー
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
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(38))
        }

        val tvCalcInfo = TextView(this).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            background = makeRoundedDrawable("#111C2E", "#22344F", 10f)
            setPadding(dp(11), dp(8), dp(11), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val btnBuyOnly = Button(this).apply {
            minHeight = dp(48)
            minimumHeight = dp(48)
            isAllCaps = false
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val btnBuyAndEquip = Button(this).apply {
            minHeight = dp(48)
            minimumHeight = dp(48)
            isAllCaps = false
            text = "⚔ 購入して即装備"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
        }

        fun updateCalcState() {
            tvQty.text = "$qty 個"
            val total = unitBuyPrice * qty
            val remain = sheet.money - total
            val totalHonor = item.requiredHonorCost * qty
            val remainHonor = sheet.remainingHonorPoints() - totalHonor
            val ok = enrolledForItem && remain >= 0 && remainHonor >= 0
            if (!enrolledForItem) {
                tvCalcInfo.text = "🔒 先にこの街の道場で【$schoolNameLabel】へ入門してください"
                tvCalcInfo.setTextColor(Color.parseColor("#FCA5A5"))
                btnBuyOnly.text = "要流派入門"
                btnBuyOnly.isEnabled = false
                btnBuyOnly.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#334155"))
                btnBuyAndEquip.isEnabled = false
                btnBuyAndEquip.alpha = 0.45f
            } else if (remainHonor < 0) {
                tvCalcInfo.text = "🎖 流派装備名誉点が ${-remainHonor}点 不足しています（必要:${totalHonor}点 / 残名誉:${sheet.remainingHonorPoints()}点）"
                tvCalcInfo.setTextColor(Color.parseColor("#FCA5A5"))
                btnBuyOnly.text = "名誉点不足（必要 ${totalHonor}点）"
                btnBuyOnly.isEnabled = false
                btnBuyOnly.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#334155"))
                btnBuyAndEquip.isEnabled = false
                btnBuyAndEquip.alpha = 0.45f
            } else if (ok) {
                val honorSuffix = if (totalHonor > 0) " ＋ 名誉${totalHonor}点" else ""
                tvCalcInfo.text = "👤 ${compactCharacterName(sheet.characterName)} ｜ 単価 ${fmtNum(unitBuyPrice)} G × $qty = 計 ${fmtNum(total)} G$honorSuffix\n💰 購入後所持金: ${fmtNum(sheet.money)} G ➔ ${fmtNum(remain)} G"
                tvCalcInfo.setTextColor(Color.parseColor("#6EE7B7"))
                btnBuyOnly.text = "🛒 購入する（${fmtNum(total)} G$honorSuffix）"
                btnBuyOnly.isEnabled = true
                btnBuyOnly.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
                btnBuyAndEquip.isEnabled = true
                btnBuyAndEquip.alpha = 1.0f
            } else {
                tvCalcInfo.text = "👤 ${compactCharacterName(sheet.characterName)} ｜ 計 ${fmtNum(total)} G（あと ${fmtNum(-remain)} G 不足）"
                tvCalcInfo.setTextColor(Color.parseColor("#FCA5A5"))
                btnBuyOnly.text = "所持金不足（あと ${fmtNum(-remain)} G）"
                btnBuyOnly.isEnabled = false
                btnBuyOnly.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#334155"))
                btnBuyAndEquip.isEnabled = false
                btnBuyAndEquip.alpha = 0.45f
            }
        }

        fun makeStepPill(lbl: String, onTap: () -> Unit): TextView = TextView(this).apply {
            text = lbl
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = makeRoundedDrawable("#1E293B", "#38BDF8", 8f)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(38)).apply { marginEnd = dp(4) }
            setOnClickListener { onTap() }
        }

        stepRow.addView(TextView(this).apply {
            text = "数量:"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        stepRow.addView(makeStepPill("－") {
            qty = (qty - 1).coerceIn(1, 99)
            updateCalcState()
        })
        stepRow.addView(tvQty)
        stepRow.addView(makeStepPill("＋") {
            qty = (qty + 1).coerceIn(1, 99)
            updateCalcState()
        })
        stepRow.addView(makeStepPill("+5") {
            qty = (qty + 5).coerceIn(1, 99)
            updateCalcState()
        })
        if (unitBuyPrice > 0 && sheet.money >= unitBuyPrice * 2) {
            stepRow.addView(makeStepPill("最大") {
                qty = (sheet.money / unitBuyPrice).coerceIn(1, 99)
                updateCalcState()
            })
        }
        root.addView(stepRow)
        root.addView(tvCalcInfo)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val showAutoEquip = equipStatus.isEquippableKind && equipStatus.canEquipNow
        btnBuyOnly.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (showAutoEquip) marginEnd = dp(6)
        }
        btnBuyOnly.setOnClickListener {
            dialog.dismiss()
            executePurchase(item, unitBuyPrice, qty, autoEquip = false)
        }
        actionRow.addView(btnBuyOnly)

        if (showAutoEquip) {
            btnBuyAndEquip.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            btnBuyAndEquip.setOnClickListener {
                dialog.dismiss()
                executePurchase(item, unitBuyPrice, qty, autoEquip = true)
            }
            actionRow.addView(btnBuyAndEquip)
        }
        root.addView(actionRow)

        updateCalcState()
        showExpandedBottomSheet(dialog, root)
    }

    private fun executePurchase(item: MasterShopItem, unitBuyPrice: Int, qty: Int, autoEquip: Boolean) {
        val sheet = activeSheet()
        val curRegId = currentRegion?.id ?: RaxiaWorldRepository.getCurrentPartyRegionId(this)
        if (item.requiredSchoolId.isNotEmpty()) {
            if (!MartialSchoolCatalog.isSchoolIdAvailableInRegion(db, item.requiredSchoolId, curRegId)) {
                Toast.makeText(this, "流派専用装備はその流派の伝授地域でのみ入手可能です", Toast.LENGTH_LONG).show()
                return
            }
            if (!MartialSchoolCatalog.isEnrolledInSchoolId(db, sheet, item.requiredSchoolId)) {
                val scName = MartialSchoolCatalog.schoolNameForId(db, item.requiredSchoolId)
                Toast.makeText(this, "先に道場で【$scName】へ入門してください", Toast.LENGTH_LONG).show()
                return
            }
        }
        val totalCost = unitBuyPrice * qty
        val totalHonor = item.requiredHonorCost * qty
        if (sheet.money < totalCost) {
            Toast.makeText(this, "所持金が不足しています（必要: ${fmtNum(totalCost)} G / 所持: ${fmtNum(sheet.money)} G）", Toast.LENGTH_SHORT).show()
            return
        }
        if (totalHonor > 0 && sheet.remainingHonorPoints() < totalHonor) {
            Toast.makeText(this, "残名誉点が不足しています（必要:${totalHonor}点 / 残名誉:${sheet.remainingHonorPoints()}点）", Toast.LENGTH_SHORT).show()
            return
        }
        val neededSpoils = item.requiredSpoilCount * qty
        if (neededSpoils > 0 && item.requiredSpoilName.isNotEmpty()) {
            val partyPool = characters.filter { it.inParty }.ifEmpty { listOf(sheet) }
            val spoilOwned = com.example.sw25floating.character.BurlightCultureCatalog.countPartySpoil(partyPool, item.requiredSpoilName)
            if (spoilOwned < neededSpoils) {
                Toast.makeText(
                    this,
                    "納品戦利品〈${item.requiredSpoilName}〉が不足しています（必要:${neededSpoils}個 / パーティ所持:${spoilOwned}個）",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            if (!com.example.sw25floating.character.BurlightCultureCatalog.consumePartySpoil(this, item.requiredSpoilName, neededSpoils)) {
                Toast.makeText(this, "納品戦利品の消費に失敗しました", Toast.LENGTH_SHORT).show()
                return
            }
            characters = CharacterRepository.loadAll(this)
        }

        val freshSheet = CharacterRepository.loadAll(this).firstOrNull { it.id == sheet.id } ?: sheet
        val inv = freshSheet.ownedInventory.toMutableList()
        if (item.id == "bl_itm_doll_orchestra_doll_random") {
            var rareWon = 0
            repeat(qty) {
                val r = kotlin.random.Random.nextInt(1, 7) + kotlin.random.Random.nextInt(1, 7)
                if (r == 12) rareWon += 1
            }
            if (rareWon > 0) {
                val rIdx = inv.indexOfFirst { it.itemId == "bl_itm_doll_orchestra_doll_rare" }
                if (rIdx >= 0) {
                    inv[rIdx] = inv[rIdx].copy(quantity = inv[rIdx].quantity + rareWon)
                } else {
                    inv.add(OwnedItemEntry("bl_itm_doll_orchestra_doll_rare", "人形楽団の人形（レア）", "gear", "地域特産品", 5000, rareWon))
                }
                Toast.makeText(this, "🎉 大当たり（2d=12）！〈人形楽団の人形（レア）〉(価値5,000G) ×${rareWon}個を引き当てました！", Toast.LENGTH_LONG).show()
            }
        }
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

        val shopLabelBuy = currentShopFacility()?.let { cleanShopDisplayName(it.name) } ?: "ショップ"
        val nextHonors = if (totalHonor > 0) {
            freshSheet.honorItems + HonorItemEntry("流派装備：〈${item.name}〉×$qty", totalHonor)
        } else {
            freshSheet.honorItems
        }
        var updated = freshSheet.withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = "自動/ショップ購入",
            expDelta = 0,
            moneyDelta = -totalCost,
            reason = "「${item.name}」×$qty 購入（$shopLabelBuy${if (totalHonor > 0) " / +${totalHonor}名誉点" else ""}）",
            newMoney = sheet.money - totalCost
        ).copy(
            ownedInventory = inv,
            honorItems = nextHonors,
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

    // ==================== モダン売却・消費ボトムシート（装備解除連動） ====================
    private fun showSellOrUseDialog(entry: OwnedItemEntry) {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        val unitSell = calcSellPrice(entry.unitPrice, shop)
        val equippedCount = countCurrentlyEquipped(sheet, entry)
        var qty = 1

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeTopSheetDrawable()
            setPadding(dp(16), dp(10), dp(16), dp(18))
        }

        root.addView(View(this).apply {
            background = makeRoundedDrawable("#475569", null, 99f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
        })

        val (catIcon, catBg, catAccent) = resolveCategoryVisual(entry.kind)
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(this).apply {
            text = catIcon
            textSize = 19f
            gravity = Gravity.CENTER
            background = makeRoundedDrawable(catBg, catAccent, 12f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(10) }
        })

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pills.addView(makeSmallPill(entry.subCategory.ifBlank { entry.kind }, catBg, catAccent))
        pills.addView(makeSmallPill("所持 ×${entry.quantity}", "#1E293B", "#E2E8F0"))
        if (equippedCount > 0) {
            pills.addView(makeSmallPill("★装備中 ×$equippedCount", "#064E3B", "#6EE7B7", marginEndDp = 0))
        }
        titleCol.addView(pills)

        titleCol.addView(TextView(this).apply {
            text = entry.name
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(2), 0, 0)
        })
        headRow.addView(titleCol)

        headRow.addView(TextView(this).apply {
            text = "✕"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            background = makeRoundedDrawable("#1E293B", "#334155", 99f)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val tvQty = TextView(this).apply {
            text = "1 / ${entry.quantity}"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(38))
        }

        val tvInfo = TextView(this).apply {
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            background = makeRoundedDrawable("#111C2E", "#22344F", 10f)
            setPadding(dp(11), dp(8), dp(11), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val hasLocalShop = shop != null
        val isCoarseUnsellable = !hasLocalShop || entry.name.startsWith("粗製のマテリアルカード") || entry.subCategory.contains("売却不可")
        val btnSell = Button(this).apply {
            minHeight = dp(48)
            minimumHeight = dp(48)
            isAllCaps = false
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
        }

        fun updateSellText() {
            tvQty.text = "$qty / ${entry.quantity}"
            val totalGain = unitSell * qty
            val remainQty = entry.quantity - qty
            val unequipWarn = if (equippedCount > 0 && remainQty < equippedCount) {
                "\n⚠ 装備中（${equippedCount}個）のため超過分の装備が自動で外れます"
            } else ""
            tvInfo.text = if (isCoarseUnsellable) {
                "この品は現在売却できません（消費・破棄のみ可能）$unequipWarn"
            } else {
                "買取単価 ${fmtNum(unitSell)} G × $qty = +${fmtNum(totalGain)} G\n💰 売却後所持金: ${fmtNum(sheet.money)} G ➔ ${fmtNum(sheet.money + totalGain)} G$unequipWarn"
            }
            tvInfo.setTextColor(Color.parseColor(if (unequipWarn.isNotEmpty()) "#FDE68A" else "#6EE7B7"))
            btnSell.text = "💰 売却する（+${fmtNum(totalGain)} G）"
        }

        val stepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        fun makeStep(lbl: String, onTap: () -> Unit): TextView = TextView(this).apply {
            text = lbl
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = makeRoundedDrawable("#1E293B", "#38BDF8", 8f)
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(38)).apply { marginEnd = dp(4) }
            setOnClickListener { onTap() }
        }

        stepRow.addView(TextView(this).apply {
            text = "数量:"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        stepRow.addView(makeStep("－") {
            qty = (qty - 1).coerceIn(1, entry.quantity)
            updateSellText()
        })
        stepRow.addView(tvQty)
        stepRow.addView(makeStep("＋") {
            qty = (qty + 1).coerceIn(1, entry.quantity)
            updateSellText()
        })
        if (entry.quantity >= 2) {
            stepRow.addView(makeStep("全部") {
                qty = entry.quantity
                updateSellText()
            })
        }
        root.addView(stepRow)
        root.addView(tvInfo)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val canConsume = isCoarseUnsellable || entry.kind in setOf("potion", "ammo", "gear", "skill_item", "consumable")

        if (!isCoarseUnsellable) {
            btnSell.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (canConsume) marginEnd = dp(6)
            }
            btnSell.setOnClickListener {
                dialog.dismiss()
                removeOwnedItemAndSyncEquip(entry, qty, gainGold = unitSell * qty, actionLabel = "売却")
            }
            actionRow.addView(btnSell)
        }

        if (canConsume) {
            actionRow.addView(Button(this).apply {
                minHeight = dp(48)
                minimumHeight = dp(48)
                isAllCaps = false
                text = "🧪 消費・破棄 (0G)"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#334155"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    dialog.dismiss()
                    removeOwnedItemAndSyncEquip(entry, qty, gainGold = 0, actionLabel = "消費")
                }
            })
        }
        root.addView(actionRow)

        updateSellText()
        showExpandedBottomSheet(dialog, root)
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

        val shopLabelSell = currentShopFacility()?.let { cleanShopDisplayName(it.name) } ?: "ショップ"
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

    // ==================== モダン・キャラ別おすすめ診断ボトムシート ====================
    private fun showRecommendationDiagnosisDialog() {
        val sheet = activeSheet()
        val shop = currentShopFacility()
        if (shop == null) {
            Toast.makeText(this, "現在地に店舗がないため店頭おすすめ診断は利用できません", Toast.LENGTH_SHORT).show()
            return
        }
        val maxRankOrd = Sw25EquipSort.rankOrder(shop.maxRank)
        val allowedKinds = shop.allowedKinds
        val specialIds = shop.specialItemIds
        val excludeMag = shop.excludeMagical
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

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeTopSheetDrawable()
            setPadding(dp(15), dp(10), dp(15), dp(16))
        }

        root.addView(View(this).apply {
            background = makeRoundedDrawable("#475569", null, 99f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(8)
            }
        })

        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        headRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = PixelArtIconRenderer.resolveForCharacterSheet(sheet),
                sizeDp = 38,
                bgHex = "#090F1D",
                borderHex = "#FBBF24"
            )
        )
        val hCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(9)
            }
        }
        hCol.addView(TextView(this).apply {
            text = "★ ${compactCharacterName(sheet.characterName)} の装備・補給診断"
            textSize = 14.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        hCol.addView(TextView(this).apply {
            text = "${fullDiag.roleHeadline} ｜ 所持金 ${fmtNum(sheet.money)} G"
            textSize = 10.8f
            setTextColor(Color.parseColor("#FDE68A"))
        })
        headRow.addView(hCol)

        headRow.addView(TextView(this).apply {
            text = "✕"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = makeRoundedDrawable("#1E293B", "#334155", 99f)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val sv = ScrollView(this)
        val bodyCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        if (fullDiag.detectedNeeds.isNotEmpty()) {
            bodyCol.addView(TextView(this).apply {
                text = fullDiag.detectedNeeds.joinToString("\n")
                textSize = 11.2f
                setLineSpacing(dpF(2f), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeRoundedDrawable("#111C2E", "#22344F", 10f)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            })
        }

        val recs = fullDiag.recommendations
        if (recs.isEmpty()) {
            bodyCol.addView(TextView(this).apply {
                text = "✅ 現在この店舗で緊急に追加購入が必要な品はありません。"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#6EE7B7"))
                setPadding(dp(4), dp(8), dp(4), dp(8))
            })
        } else {
            for (r in recs) {
                val (icon, bg, acc) = resolveCategoryVisual(r.item.kind)
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    background = makeRoundedDrawable("#132036", if (r.affordable) "#F59E0B" else "#334155", 11f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    setOnClickListener {
                        dialog.dismiss()
                        showPurchaseDialog(r.item)
                    }
                }
                card.addView(TextView(this).apply {
                    text = icon
                    textSize = 16f
                    gravity = Gravity.CENTER
                    background = makeRoundedDrawable(bg, acc, 10f)
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(9) }
                })
                val cCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                cCol.addView(TextView(this).apply {
                    text = "★[${r.badge}] ${r.item.name}"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                })
                cCol.addView(TextView(this).apply {
                    text = r.reason
                    textSize = 10.8f
                    setTextColor(Color.parseColor(if (r.affordable) "#6EE7B7" else "#FDE68A"))
                })
                card.addView(cCol)

                card.addView(TextView(this).apply {
                    text = "${fmtNum(r.buyPrice)} G ›"
                    textSize = 12.2f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (r.affordable) "#FBBF24" else "#FCA5A5"))
                })
                bodyCol.addView(card)
            }
        }

        sv.addView(bodyCol)
        root.addView(sv)
        showExpandedBottomSheet(dialog, root)
    }

    // ==================== 低確率出現：流通する掘り出し物のアビス強化武具（定価50%＋アビス強化1つ＋カース1つ） ====================
    private fun showBargainAbyssWeaponDialog() {
        val shop = currentShopFacility() ?: return
        val sheet = activeSheet()
        val cal = RaxiaWorldRepository.loadCalendar(this)
        val boughtKey = "${RaxiaWorldRepository.KV_BARGAIN_BOUGHT_PREFIX}${shop.id}_${cal.dayStampKey()}"
        if (RaxiaWorldRepository.isBargainAbyssBoughtToday(this, shop)) {
            Toast.makeText(this, "本日の掘り出し物アビス武具は購入済みです", Toast.LENGTH_LONG).show()
            return
        }

        val offers = RaxiaWorldRepository.evaluateDailyBargainAbyssOffers(
            context = this,
            shop = shop,
            allCatalogItems = allCatalogItems,
            priceCalc = { calcBuyPrice(it, shop) }
        )
        if (offers.isEmpty()) {
            Toast.makeText(this, "本日はアビス強化付きの掘り出し物の入荷はありません（低確率で日替わり出現します）", Toast.LENGTH_LONG).show()
            updateFacilityBanner()
            return
        }

        val labels = offers.map { off ->
            "🕳 [${off.item.rank}] ${off.item.name}（半額特価: ${fmtNum(off.halfPriceGold)} G）\n" +
                "  ✨アビス強化: 【${off.enhanceDisplayTitle}】 ／ ⛓カース: ${off.curse.code}${off.curse.title}(${off.curse.timing})"
        }

        StyledChoiceDialog.show(
            context = this,
            title = "🕳 掘り出し物アビス強化武具（低確率入荷・半額）",
            subtitle = "対象: ${compactCharacterName(sheet.characterName)}（所持金 ${fmtNum(sheet.money)} G）",
            options = labels
        ) { idx ->
            val off = offers[idx]
            val pickedItem = off.item
            val curse = off.curse
            val halfPrice = off.halfPriceGold
            if (sheet.money < halfPrice) {
                Toast.makeText(this, "所持金が不足しています（必要:${fmtNum(halfPrice)}G）", Toast.LENGTH_SHORT).show()
                return@show
            }
            val cursedName = "${pickedItem.name}［${off.enhanceDisplayTitle}／${curse.title.replace("「", "").replace("」", "")}］"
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
                reason = "掘り出し物アビス強化武具「$cursedName」購入（${cleanShopDisplayName(shop.name)}）",
                newMoney = sheet.money - halfPrice
            ).copy(ownedInventory = inv)

            if (pickedItem.kind == "weapon") {
                val mw = cachedWeapons.firstOrNull { it.id == pickedItem.id }
                if (mw != null) {
                    val sk = Sw25EquipRules.evaluateWeaponEligibility(sheet, mw).recommendedSkillKey
                    val baseW = WeaponEntry(
                        name = cursedName,
                        usage = mw.usage,
                        reqStr = mw.reqStr,
                        hitMod = mw.hit,
                        k = mw.k,
                        critical = mw.c,
                        extraDb = mw.db,
                        category = mw.displayCategory,
                        skillKey = sk,
                        note = ""
                    )
                    val enhancedW = RaxiaWorldRepository.applyAbyssEnhancementToWeapon(
                        weapon = baseW,
                        enhanceType = off.enhanceSpec.code,
                        chosenCurse = curse,
                        subChoice = off.enhanceSubPick
                    )
                    updated = updated.copy(weapons = updated.weapons + enhancedW)
                }
            } else {
                val ma = cachedArmors.firstOrNull { it.id == pickedItem.id }
                if (ma != null) {
                    val baseA = ArmorEntry(
                        name = cursedName,
                        category = ma.displayCategory,
                        reqStr = ma.reqStr,
                        evaMod = ma.eva,
                        defPoint = ma.def,
                        note = "",
                        equipped = false
                    )
                    val enhancedA = RaxiaWorldRepository.applyAbyssEnhancementToArmor(
                        armor = baseA,
                        enhanceType = off.enhanceSpec.code,
                        chosenCurse = curse,
                        subChoice = off.enhanceSubPick
                    )
                    updated = updated.copy(armors = updated.armors + enhancedA)
                }
            }

            db.setKv(boughtKey, "1")
            updateFacilityBanner()
            saveUpdatedSheet(updated)
            Toast.makeText(this, "🕳 掘り出し物「$cursedName」を ${fmtNum(halfPrice)} G で入手しました！", Toast.LENGTH_LONG).show()
        }
    }

    // ==================== MODパック管理ダイアログ ====================
    private fun showModPackManagerDialog() {
        val packs = db.listDataPacks()
        val lines = packs.map {
            val tag = if (it.isMaster) "[標準]" else "[MOD]"
            "$tag ${it.name} v${it.version} (${it.packId})"
        }
        val msg = lines.joinToString("\n") +
            "\n\n※JSON形式のMODパックを読み込むことで、オリジナル武器・防具・装飾品・消耗品・地域限定ショップを追加できます。"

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
                            refreshFilterBarUi()
                            refreshList()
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
        val sortMode = sortOptions.getOrNull(selectedSortIndex)?.first ?: "cat_price_asc"
        if (sortMode == "flat_price_asc") return "FLAT_ALL"
        return "${item.kind}::${item.subCategoryJa}"
    }

    private fun sectionTitleForBuyPosition(position: Int, sheetName: String): String {
        if (position < pinnedRecommendedCount) {
            return "★ ${compactCharacterName(sheetName)}へのおすすめ（${pinnedRecommendedCount}件）"
        }
        if (position < pinnedRecommendedCount + pinnedSpecialtyCount) {
            val regName = currentRegion?.name?.substringBefore("（") ?: "この街"
            return "🌟 ${regName}の地域特産・限定品（${pinnedSpecialtyCount}件）"
        }
        val item = displayedBuyItems.getOrNull(position) ?: return ""
        val sortMode = sortOptions.getOrNull(selectedSortIndex)?.first ?: "cat_price_asc"
        if (sortMode == "flat_price_asc") {
            return "🏪 商品一覧（全カテゴリ横断・値段順）"
        }
        val (icon, _, _) = resolveCategoryVisual(item.kind)
        val kindLbl = Sw25EquipSort.shopKindLabel(item.kind)
        return if (item.subCategoryJa.isBlank() || item.subCategoryJa == kindLbl) {
            "$icon $kindLbl"
        } else {
            "$icon $kindLbl ／ ${item.subCategoryJa}"
        }
    }

    // ==================== モダン商品・所持品カードリスト Adapter ====================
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
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(3)
                        bottomMargin = dp(4)
                    }
                }

                val cardRow = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(9), dp(10), dp(9))
                }

                val tvIconBadge = TextView(this@ShopActivity).apply {
                    textSize = 17f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                        marginEnd = dp(10)
                    }
                }

                val leftCol = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                val tvTitle = TextView(this@ShopActivity).apply {
                    textSize = 13.2f
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                val tvMetaPills = TextView(this@ShopActivity).apply {
                    textSize = 10.2f
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(1), 0, 0)
                }
                val tvRecReason = TextView(this@ShopActivity).apply {
                    textSize = 10.6f
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(7), dp(3), dp(7), dp(3))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(3) }
                }
                val tvSub = TextView(this@ShopActivity).apply {
                    textSize = 10.8f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(2), 0, 0)
                }
                val tvDesc = TextView(this@ShopActivity).apply {
                    textSize = 10.2f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(2), 0, 0)
                }
                leftCol.addView(tvTitle)
                leftCol.addView(tvMetaPills)
                leftCol.addView(tvRecReason)
                leftCol.addView(tvSub)
                leftCol.addView(tvDesc)

                val rightCol = LinearLayout(this@ShopActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                }
                val tvPrice = TextView(this@ShopActivity).apply {
                    textSize = 13.2f
                    setTypeface(null, Typeface.BOLD)
                }
                val tvStock = TextView(this@ShopActivity).apply {
                    textSize = 9.8f
                    setPadding(0, dp(1), 0, dp(4))
                }
                val tvActionBadge = TextView(this@ShopActivity).apply {
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(dp(11), dp(4), dp(11), dp(4))
                }
                rightCol.addView(tvPrice)
                rightCol.addView(tvStock)
                rightCol.addView(tvActionBadge)

                cardRow.addView(tvIconBadge)
                cardRow.addView(leftCol)
                cardRow.addView(rightCol)

                outerView.addView(tvSectionHeader)
                outerView.addView(cardRow)
                holder = RowHolder(
                    tvSectionHeader = tvSectionHeader,
                    cardRow = cardRow,
                    tvIconBadge = tvIconBadge,
                    tvTitle = tvTitle,
                    tvMetaPills = tvMetaPills,
                    tvRecReason = tvRecReason,
                    tvSub = tvSub,
                    tvDesc = tvDesc,
                    tvPrice = tvPrice,
                    tvStock = tvStock,
                    tvActionBadge = tvActionBadge
                )
                outerView.tag = holder
            } else {
                outerView = convertView as LinearLayout
                holder = outerView.tag as RowHolder
            }

            val sheet = activeSheet()
            val shop = currentShopFacility()

            if (isSellMode) {
                holder.tvSectionHeader.visibility = View.GONE
                holder.tvRecReason.visibility = View.GONE

                val owned = displayedOwnedItems[position]
                val eqCount = countCurrentlyEquipped(sheet, owned)
                val unitSell = calcSellPrice(owned.unitPrice, shop)
                val (icon, catBg, catAcc) = resolveCategoryVisual(owned.kind)

                holder.cardRow.background = makeRoundedDrawable(
                    fillHex = "#111C2E",
                    strokeHex = if (eqCount > 0) "#10B981" else "#22324D",
                    cornerDp = 12f
                )
                holder.tvIconBadge.text = icon
                holder.tvIconBadge.background = makeRoundedDrawable(catBg, catAcc, 11f)

                holder.tvTitle.text = owned.name
                holder.tvTitle.setTextColor(Color.WHITE)

                val metaTokens = mutableListOf<String>()
                metaTokens.add("所持 ×${owned.quantity}")
                if (eqCount > 0) metaTokens.add("★装備中 ×$eqCount")
                metaTokens.add(owned.subCategory.ifBlank { owned.kind })
                holder.tvMetaPills.text = metaTokens.joinToString("  ｜  ")
                holder.tvMetaPills.setTextColor(Color.parseColor(if (eqCount > 0) "#6EE7B7" else "#7DD3FC"))

                holder.tvSub.text = "基準単価 ${fmtNum(owned.unitPrice)} G"
                holder.tvSub.setTextColor(Color.parseColor("#94A3B8"))
                holder.tvDesc.visibility = View.GONE

                if (shop == null || owned.name.startsWith("粗製のマテリアルカード") || owned.subCategory.contains("売却不可")) {
                    holder.tvPrice.text = "売却不可"
                    holder.tvPrice.setTextColor(Color.parseColor("#94A3B8"))
                    holder.tvStock.text = "消費のみ"
                    holder.tvStock.setTextColor(Color.parseColor("#64748B"))
                    holder.tvActionBadge.text = "使う"
                    holder.tvActionBadge.setTextColor(Color.WHITE)
                    holder.tvActionBadge.background = makeRoundedDrawable("#334155", "#475569", 99f)
                } else {
                    holder.tvPrice.text = "+${fmtNum(unitSell)} G"
                    holder.tvPrice.setTextColor(Color.parseColor("#FBBF24"))
                    holder.tvStock.text = "買取単価"
                    holder.tvStock.setTextColor(Color.parseColor("#94A3B8"))
                    holder.tvActionBadge.text = "売却・使う"
                    holder.tvActionBadge.setTextColor(Color.parseColor("#0F172A"))
                    holder.tvActionBadge.background = makeRoundedDrawable("#F59E0B", null, 99f)
                }
            } else {
                val curSecKey = sectionKeyForBuyPosition(position)
                val prevSecKey = if (position > 0) sectionKeyForBuyPosition(position - 1) else ""
                val isRecRow = position < pinnedRecommendedCount
                val isSpecRow = !isRecRow && position < pinnedRecommendedCount + pinnedSpecialtyCount

                if (position == 0 || curSecKey != prevSecKey) {
                    holder.tvSectionHeader.visibility = View.VISIBLE
                    holder.tvSectionHeader.text = sectionTitleForBuyPosition(position, sheet.characterName)
                    when {
                        isRecRow -> {
                            holder.tvSectionHeader.setTextColor(Color.parseColor("#FDE68A"))
                            holder.tvSectionHeader.background = makeRoundedDrawable("#332007", "#B45309", 8f)
                        }
                        isSpecRow -> {
                            holder.tvSectionHeader.setTextColor(Color.parseColor("#A7F3D0"))
                            holder.tvSectionHeader.background = makeRoundedDrawable("#063729", "#059669", 8f)
                        }
                        else -> {
                            holder.tvSectionHeader.setTextColor(Color.parseColor("#BAE6FD"))
                            holder.tvSectionHeader.background = makeRoundedDrawable("#0F2138", "#1E3A5F", 8f)
                        }
                    }
                } else {
                    holder.tvSectionHeader.visibility = View.GONE
                }

                val item = displayedBuyItems[position]
                val buyPrice = calcBuyPrice(item, shop)
                val ownedQty = countOwnedOfItem(sheet, item)
                val canAfford = sheet.money >= buyPrice
                val rec = if (isRecRow || selectedBuyCategory == FILTER_RECOMMENDED) activeRecommendationMap[item.id] else null
                val isSpecialItem = item.isRegionalSpecialty || (shop != null && item.id in shop.specialItemIds)
                val (icon, catBg, catAcc) = resolveCategoryVisual(item.kind)

                holder.cardRow.background = makeRoundedDrawable(
                    fillHex = if (rec != null) "#142238" else "#111C2E",
                    strokeHex = when {
                        rec != null && canAfford -> "#F59E0B"
                        rec != null -> "#78350F"
                        isSpecialItem -> "#059669"
                        else -> "#22324D"
                    },
                    cornerDp = 12f
                )

                holder.tvIconBadge.text = icon
                holder.tvIconBadge.background = makeRoundedDrawable(catBg, catAcc, 11f)

                holder.tvTitle.text = item.name
                holder.tvTitle.setTextColor(Color.parseColor(if (canAfford) "#FFFFFF" else "#CBD5E1"))

                val eqEval = evaluateShopItemEquipStatus(sheet, item)
                val tags = mutableListOf<String>()
                if (item.requiredSchoolId.isNotEmpty()) {
                    tags.add(if (item.requiredHonorCost > 0) "🥋流派専用(+${item.requiredHonorCost}名誉)" else "🥋流派専用")
                }
                if (item.rank.isNotBlank() && item.rank != "-") tags.add("ランク${item.rank}")
                if (item.isMagical) tags.add("◆魔法")
                if (isSpecialItem && item.requiredSchoolId.isEmpty()) tags.add("🌟特産")
                if (item.isModItem) tags.add("MOD")
                tags.add(item.subCategoryJa.ifBlank { Sw25EquipSort.shopKindLabel(item.kind) })
                eqEval.badgeNote?.let { tags.add(it) }
                holder.tvMetaPills.text = tags.joinToString(" ｜ ")
                holder.tvMetaPills.setTextColor(
                    Color.parseColor(
                        when {
                            eqEval.isHardBlock -> "#FB7185"
                            eqEval.badgeNote?.startsWith("⚠") == true -> "#FBBF24"
                            isSpecialItem -> "#6EE7B7"
                            else -> "#7DD3FC"
                        }
                    )
                )

                if (rec != null) {
                    holder.tvRecReason.visibility = View.VISIBLE
                    holder.tvRecReason.text = "★ ${rec.badge}：${rec.reason}"
                    holder.tvRecReason.setTextColor(Color.parseColor(if (rec.affordable) "#A7F3D0" else "#FDE68A"))
                    holder.tvRecReason.background = makeRoundedDrawable(
                        fillHex = if (rec.affordable) "#073628" else "#332007",
                        strokeHex = null,
                        cornerDp = 7f
                    )
                } else {
                    holder.tvRecReason.visibility = View.GONE
                }

                if (item.statsSummary.isNotBlank()) {
                    holder.tvSub.visibility = View.VISIBLE
                    holder.tvSub.text = item.statsSummary
                    holder.tvSub.setTextColor(Color.parseColor("#CBD5E1"))
                } else {
                    holder.tvSub.visibility = View.GONE
                }

                if (item.description.isNotBlank()) {
                    holder.tvDesc.visibility = View.VISIBLE
                    holder.tvDesc.text = item.description
                    holder.tvDesc.setTextColor(Color.parseColor("#94A3B8"))
                } else {
                    holder.tvDesc.visibility = View.GONE
                }

                holder.tvPrice.text = "${fmtNum(buyPrice)} G"
                holder.tvPrice.setTextColor(Color.parseColor(if (canAfford) "#FBBF24" else "#FCA5A5"))

                when {
                    ownedQty > 0 && !canAfford -> {
                        holder.tvStock.text = "所持×$ownedQty / あと${fmtNum(buyPrice - sheet.money)}G"
                        holder.tvStock.setTextColor(Color.parseColor("#FCA5A5"))
                    }
                    ownedQty > 0 -> {
                        holder.tvStock.text = "所持済 ×$ownedQty"
                        holder.tvStock.setTextColor(Color.parseColor("#6EE7B7"))
                    }
                    !canAfford -> {
                        holder.tvStock.text = "あと ${fmtNum(buyPrice - sheet.money)} G"
                        holder.tvStock.setTextColor(Color.parseColor("#FCA5A5"))
                    }
                    else -> {
                        holder.tvStock.text = "未所持"
                        holder.tvStock.setTextColor(Color.parseColor("#64748B"))
                    }
                }

                when {
                    rec != null && canAfford -> {
                        holder.tvActionBadge.text = "★ 購入"
                        holder.tvActionBadge.setTextColor(Color.parseColor("#0F172A"))
                        holder.tvActionBadge.background = makeRoundedDrawable("#F59E0B", null, 99f)
                    }
                    canAfford -> {
                        holder.tvActionBadge.text = "購入"
                        holder.tvActionBadge.setTextColor(Color.WHITE)
                        holder.tvActionBadge.background = makeRoundedDrawable("#0284C7", "#38BDF8", 99f)
                    }
                    else -> {
                        holder.tvActionBadge.text = "詳細"
                        holder.tvActionBadge.setTextColor(Color.parseColor("#94A3B8"))
                        holder.tvActionBadge.background = makeRoundedDrawable("#1E293B", "#334155", 99f)
                    }
                }
            }

            return outerView
        }
    }

    private data class RowHolder(
        val tvSectionHeader: TextView,
        val cardRow: LinearLayout,
        val tvIconBadge: TextView,
        val tvTitle: TextView,
        val tvMetaPills: TextView,
        val tvRecReason: TextView,
        val tvSub: TextView,
        val tvDesc: TextView,
        val tvPrice: TextView,
        val tvStock: TextView,
        val tvActionBadge: TextView
    )
}
