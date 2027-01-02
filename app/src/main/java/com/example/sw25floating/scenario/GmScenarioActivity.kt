package com.example.sw25floating.scenario

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.example.sw25floating.R
import com.example.sw25floating.calc.RatingCalculator
import com.example.sw25floating.character.CharacterActivity
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.shop.ShopActivity
import android.text.TextUtils
import com.example.sw25floating.world.NpcConversationEngine
import com.example.sw25floating.world.TownMapAndBuildingEngine
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.WorldCombatPayload
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.WorldMapActivity
import org.json.JSONObject

/**
 * オープンワールド地域連動・アプリGM進行＆現代的会話画面・状況別行為判定・ビジュアル街区/迷宮探索アクティビティ
 * - シナリオ発生地域への到着または重要NPCとの会話からシームレスに移行
 * - 『ヴァイスシティ ―悪徳の贄―』6×9街区探索＆キャンペーン（全36街区d66配置・4大実力者・魔神化・全3導入＆3エンディング）
 * - 『冒険の国グランゼール』公式シナリオ①『魔剣の迷宮〈欠片喰らい〉の冒険』＆公式シナリオ②『夜の目を追え』
 * - ラクシア各地の一般有名人NPCとのオープンワールド現代チャット会話モード
 * - DataPackImporter で追加された地域拡張JSONシナリオ
 */
class GmScenarioActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SCENARIO_ID = "extra_scenario_id"
        const val EXTRA_FOCUS_NPC_TARGET = "extra_focus_npc_target"
        const val EXTRA_TRIGGER_NPC_NAME = "extra_trigger_npc_name"
        const val EXTRA_FREE_TALK_NPC_ID = "extra_free_talk_npc_id"
        const val EXTRA_BUILDING_ID = "extra_building_id"
        const val EXTRA_BUILDING_NAME = "extra_building_name"
        const val EXTRA_RESIDENT_JSON = "extra_resident_json"
    }

    private lateinit var db: Sw25Database
    private lateinit var ratingCalculator: RatingCalculator

    private lateinit var tvHeaderTitle: TextView
    private lateinit var tvHeaderSub: TextView
    private lateinit var btnToggleMap: Button
    private lateinit var containerPartyHud: LinearLayout
    private lateinit var frameMapPanel: FrameLayout
    private lateinit var dungeonMapView: DungeonMapView
    private lateinit var btnMapResize: Button
    private lateinit var tvMapLegend: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var containerChat: LinearLayout
    private lateinit var rowChoiceDockHeader: LinearLayout
    private lateinit var tvChoicePrompt: TextView
    private lateinit var tvChoiceDockToggle: TextView
    private lateinit var scrollChoices: ScrollView
    private lateinit var containerChoices: LinearLayout

    private var activeScenarioId: String = ""
    private var freeTalkNpc: WorldNpc? = null
    private var freeTalkResident: TownMapAndBuildingEngine.TownResident? = null
    private var freeTalkRegion: WorldRegion? = null
    private var freeTalkBuildingId: String = ""
    private var freeTalkBuildingName: String = ""
    private var isChoiceDockCollapsed: Boolean = false
    private var state: ScenarioRuntimeState = ScenarioRuntimeState(ScenarioSaveRepository.SCENARIO_1_ID)
    private var isMapPanelVisible: Boolean = false
    private var isMapPanelExpanded: Boolean = false
    private var currentChoices: List<ScenarioChoiceOption> = emptyList()
    private var lastRenderedChatCount: Int = 0
    private var inlineChoiceSectionView: View? = null
    private var activeChoiceSheetDialog: BottomSheetDialog? = null

    private val scenarioBattleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val pendingId = state.pendingBattleId
            if (pendingId.isBlank()) return@registerForActivityResult
            state.pendingBattleId = ""

            var victory = false
            var defeatedLvSum = 0
            var bossCapturedAlive: Boolean? = null

            val rawJson = result.data?.getStringExtra(CombatActivity.EXTRA_SCENARIO_RESULT_JSON).orEmpty()
            if (result.resultCode == Activity.RESULT_OK && rawJson.isNotBlank()) {
                try {
                    val obj = JSONObject(rawJson)
                    victory = obj.optBoolean("victory", false)
                    defeatedLvSum = obj.optInt("defeatedLvSum", 0)
                    if (obj.has("bossCapturedAlive")) bossCapturedAlive = obj.optBoolean("bossCapturedAlive", true)
                    val hpObj = obj.optJSONObject("allyHp")
                    val mpObj = obj.optJSONObject("allyMp")
                    if (hpObj != null || mpObj != null) {
                        for ((cid, curSt) in state.pcStatuses.entries.toList()) {
                            val newHp = hpObj?.optInt(cid, curSt.currentHp) ?: curSt.currentHp
                            val newMp = mpObj?.optInt(cid, curSt.currentMp) ?: curSt.currentMp
                            state.pcStatuses[cid] = curSt.copy(
                                currentHp = newHp.coerceIn(0, curSt.maxHp),
                                currentMp = newMp.coerceIn(0, curSt.maxMp)
                            )
                        }
                    }
                } catch (_: Exception) {
                }
            }

            dispatchBattleFinished(pendingId, victory, defeatedLvSum, bossCapturedAlive)
            if (freeTalkNpc == null && freeTalkResident == null) {
                ScenarioSaveRepository.saveState(this, state)
            }
            renderAll(scrollToBottom = true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gm_scenario)

        db = Sw25Database.getInstance(this)
        ratingCalculator = RatingCalculator(this)

        bindViews()
        setupControls()

        val freeNpcId = intent.getStringExtra(EXTRA_FREE_TALK_NPC_ID).orEmpty()
        val residentJson = intent.getStringExtra(EXTRA_RESIDENT_JSON).orEmpty()
        freeTalkBuildingId = intent.getStringExtra(EXTRA_BUILDING_ID).orEmpty()
        freeTalkBuildingName = intent.getStringExtra(EXTRA_BUILDING_NAME).orEmpty()
        val requestedId = intent.getStringExtra(EXTRA_SCENARIO_ID).orEmpty()
        val focusTarget = intent.getStringExtra(EXTRA_FOCUS_NPC_TARGET).orEmpty()
        val triggerNpcName = intent.getStringExtra(EXTRA_TRIGGER_NPC_NAME).orEmpty()

        if (residentJson.isNotBlank()) {
            try {
                val res = TownMapAndBuildingEngine.TownResident.fromJson(JSONObject(residentJson))
                startResidentTalkSession(res)
                return
            } catch (_: Exception) {
            }
        }

        if (freeNpcId.isNotBlank()) {
            val npc = db.loadWorldNpcs().firstOrNull { it.id == freeNpcId }
            if (npc != null) {
                startFreeTalkNpcSession(npc)
                return
            }
        }

        if (requestedId.isNotBlank()) {
            loadAndStartScenario(requestedId, focusTarget, triggerNpcName)
        } else {
            // 現在地に紐づくシナリオを解決（グローバル選択メニューは出さず現在地オープンワールド準拠）
            val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
            val regional = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, curRegId)
                ?: ScenarioSaveRepository.listScenariosForRegion(db, curRegId).firstOrNull()
            if (regional != null) {
                loadAndStartScenario(regional.scenarioId, focusTarget, triggerNpcName)
            } else {
                Toast.makeText(this, "現在地には進行中のシナリオがありません。世界地図から各地を旅して重要NPCや街を訪ねましょう！", Toast.LENGTH_LONG).show()
                navigateToWorldMapRegion(curRegId)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (activeScenarioId.isNotBlank()) {
            val party = ScenarioPartyHelper.loadActiveParty(this)
            state.syncPartySheets(party)
            renderAll(scrollToBottom = false)
        }
    }

    override fun onDestroy() {
        activeChoiceSheetDialog?.dismiss()
        activeChoiceSheetDialog = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun bindViews() {
        tvHeaderTitle = findViewById(R.id.tv_scenario_header_title)
        tvHeaderSub = findViewById(R.id.tv_scenario_header_sub)
        btnToggleMap = findViewById(R.id.btn_toggle_dungeon_map)
        containerPartyHud = findViewById(R.id.container_party_hud_chips)
        frameMapPanel = findViewById(R.id.frame_dungeon_map_panel)
        dungeonMapView = findViewById(R.id.dungeon_map_view)
        btnMapResize = findViewById(R.id.btn_dungeon_map_resize)
        tvMapLegend = findViewById(R.id.tv_dungeon_map_legend)
        scrollChat = findViewById(R.id.scroll_chat_timeline)
        containerChat = findViewById(R.id.container_chat_messages)
        rowChoiceDockHeader = findViewById(R.id.row_choice_dock_header)
        tvChoicePrompt = findViewById(R.id.tv_choice_dock_prompt)
        tvChoiceDockToggle = findViewById(R.id.tv_choice_dock_toggle)
        scrollChoices = findViewById(R.id.scroll_player_choices)
        containerChoices = findViewById(R.id.container_player_choices)
    }

    private fun setupControls() {
        findViewById<Button>(R.id.btn_scenario_back).setOnClickListener {
            if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
            finish()
        }
        findViewById<Button>(R.id.btn_scenario_switch).setOnClickListener {
            if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
            navigateToWorldMapRegion(RaxiaWorldRepository.getCurrentPartyRegionId(this))
        }
        findViewById<Button>(R.id.btn_scenario_party_menu).setOnClickListener {
            showExplorationSupportDialog()
        }

        val toggleDockListener = View.OnClickListener {
            isChoiceDockCollapsed = !isChoiceDockCollapsed
            renderChoiceDock()
        }
        rowChoiceDockHeader.setOnClickListener(toggleDockListener)
        tvChoiceDockToggle.setOnClickListener(toggleDockListener)

        btnToggleMap.setOnClickListener {
            isMapPanelVisible = !isMapPanelVisible
            renderDungeonMapSection()
        }
        findViewById<Button>(R.id.btn_dungeon_map_center).setOnClickListener {
            dungeonMapView.focusOnRoom(state.currentRoomId)
        }
        btnMapResize.setOnClickListener {
            isMapPanelExpanded = !isMapPanelExpanded
            val lp = frameMapPanel.layoutParams
            lp.height = dp(if (isMapPanelExpanded) 310 else 185)
            frameMapPanel.layoutParams = lp
            btnMapResize.text = if (isMapPanelExpanded) "🔽標準" else "🔍拡大"
        }

        dungeonMapView.onRoomTapped = { tappedRoom ->
            handleMapRoomTap(tappedRoom)
        }
    }

    private fun navigateToWorldMapRegion(regionId: String) {
        if (freeTalkNpc == null && activeScenarioId.isNotBlank()) {
            ScenarioSaveRepository.saveState(this, state)
        }
        val intent = Intent(this, WorldMapActivity::class.java)
            .putExtra(WorldMapActivity.EXTRA_FOCUS_REGION_ID, regionId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    private fun loadAndStartScenario(
        scenarioId: String,
        focusTarget: String = "",
        triggerNpcName: String = ""
    ) {
        freeTalkNpc = null
        freeTalkResident = null
        freeTalkRegion = null
        activeScenarioId = scenarioId

        // シナリオの舞台地域へオープンワールド現在地を同期
        when (scenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID, ScenarioSaveRepository.SCENARIO_2_ID ->
                RaxiaWorldRepository.setPartyRegion(this, "bullight_granzale")
            KingsfallScenarioEngine.SCENARIO_KF1_ID, KingsfallScenarioEngine.SCENARIO_KF2_ID ->
                RaxiaWorldRepository.setPartyRegion(this, "dorden_kingsfall")
            DemonsLineCampaignEngine.SCENARIO_ID -> {
                val cur = RaxiaWorldRepository.getCurrentPartyRegionId(this)
                if (cur !in setOf("kolgana_kurzholm", "kolgana_tuulhidar", "kolgana_oksushilda")) {
                    RaxiaWorldRepository.setPartyRegion(this, "kolgana_kurzholm")
                }
            }
            ViceCityCampaignEngine.SCENARIO_ID -> {
                val cur = RaxiaWorldRepository.getCurrentPartyRegionId(this)
                if (cur != "kolgana_vice_city") {
                    RaxiaWorldRepository.setPartyRegion(this, "kolgana_vice_city")
                }
            }
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK3_ID ->
                RaxiaWorldRepository.setPartyRegion(this, "ursila_cyrekode")
            YushizAcademyEngine.SCENARIO_YSZ1_ID,
            YushizAcademyEngine.SCENARIO_YSZ2_ID,
            YushizAcademyEngine.SCENARIO_YSZ3_ID,
            YushizAcademyEngine.LEGACY_YSZ1_ID,
            YushizAcademyEngine.LEGACY_YSZ2_ID ->
                RaxiaWorldRepository.setPartyRegion(this, "bullight_yushiz")
            GriffonRoadCampaignEngine.SCENARIO_ID -> {
                val cur = RaxiaWorldRepository.getCurrentPartyRegionId(this)
                if (cur !in GriffonRoadCampaignEngine.AURELM_REGIONS) {
                    RaxiaWorldRepository.setPartyRegion(this, "aurelm_zelgafort")
                }
            }
            MakajahatDarknessScenarioEngine.SCENARIO_ID ->
                RaxiaWorldRepository.setPartyRegion(this, "bullight_makajahat")
            BattleMasteryArenaEngine.SCENARIO_ID -> {
                val cur = RaxiaWorldRepository.getCurrentPartyRegionId(this)
                if (cur !in setOf("bullight_jiniasta", "bullight_makajahat", "bullight_granzale", "bullight_harves")) {
                    RaxiaWorldRepository.setPartyRegion(this, "bullight_jiniasta")
                }
            }
            else -> {
                val custom = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == scenarioId }
                if (custom != null && custom.regionId.isNotBlank()) {
                    RaxiaWorldRepository.setPartyRegion(this, custom.regionId)
                }
            }
        }

        state = ScenarioSaveRepository.loadState(this, scenarioId)
        val wasEmpty = state.chatHistory.isEmpty()

        when (scenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID -> Scenario1ShardEaterEngine.ensureInitialized(this, state)
            ScenarioSaveRepository.SCENARIO_2_ID -> Scenario2ChaseNightEyeEngine.ensureInitialized(this, state)
            KingsfallScenarioEngine.SCENARIO_KF1_ID, KingsfallScenarioEngine.SCENARIO_KF2_ID -> KingsfallScenarioEngine.ensureInitialized(this, state)
            DemonsLineCampaignEngine.SCENARIO_ID -> DemonsLineCampaignEngine.ensureInitialized(this, state)
            ViceCityCampaignEngine.SCENARIO_ID -> ViceCityCampaignEngine.ensureInitialized(this, state, focusTarget)
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK3_ID -> CyrekodeScenarioEngine.ensureInitialized(this, state)
            YushizAcademyEngine.SCENARIO_YSZ1_ID,
            YushizAcademyEngine.SCENARIO_YSZ2_ID,
            YushizAcademyEngine.SCENARIO_YSZ3_ID,
            YushizAcademyEngine.LEGACY_YSZ1_ID,
            YushizAcademyEngine.LEGACY_YSZ2_ID -> YushizAcademyEngine.ensureInitialized(this, state)
            GriffonRoadCampaignEngine.SCENARIO_ID -> GriffonRoadCampaignEngine.ensureInitialized(this, state)
            MakajahatDarknessScenarioEngine.SCENARIO_ID -> MakajahatDarknessScenarioEngine.ensureInitialized(this, state)
            BattleMasteryArenaEngine.SCENARIO_ID -> BattleMasteryArenaEngine.ensureInitialized(this, state)
            else -> ensureCustomScenarioInitialized(scenarioId)
        }

        if (!wasEmpty && triggerNpcName.isNotBlank() && scenarioId != ViceCityCampaignEngine.SCENARIO_ID) {
            state.appendGm("街で『$triggerNpcName』を訪ね、現在の冒険の進行を確認しました。", "🗣 $triggerNpcName")
        }

        isMapPanelVisible = false
        ScenarioSaveRepository.saveState(this, state)
        renderAll(scrollToBottom = true)
    }

    // =========================================================================
    // オープンワールド一般NPC会話モード（ラクシア全土の有名人NPCと現代チャット対話）
    // =========================================================================
    private fun startFreeTalkNpcSession(npc: WorldNpc) {
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        val npcRegion = db.loadWorldRegions().firstOrNull { it.id == npc.regionId }
        val assignedBld = if (npcRegion != null) TownMapAndBuildingEngine.findBuildingForNpc(db, npcRegion, npc) else null

        // 建物限定会話ルール：現在地に滞在し、かつ該当する建物に入館している場合のみ会話成立
        if (curRegId != npc.regionId || freeTalkBuildingId.isBlank() || (assignedBld != null && assignedBld.id != freeTalkBuildingId)) {
            val reqBldName = assignedBld?.name ?: "該当施設・建物"
            val reqRegName = npcRegion?.name?.substringBefore("（") ?: npc.regionId
            Toast.makeText(
                this,
                "『${npc.name}』と会話するには「$reqRegName」の建物『$reqBldName』に入館してください",
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }
        if (freeTalkBuildingName.isBlank() && assignedBld != null) {
            freeTalkBuildingName = assignedBld.name
        }

        freeTalkNpc = npc
        freeTalkResident = null
        freeTalkRegion = npcRegion
        activeScenarioId = "freetalk_${npc.id}"
        state = ScenarioRuntimeState(activeScenarioId)
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)
        state.inDungeonMapMode = false
        isMapPanelVisible = false
        isChoiceDockCollapsed = false

        NpcConversationEngine.initializeConversationSession(
            ctx = this,
            db = db,
            npc = npc,
            region = freeTalkRegion,
            state = state,
            buildingName = freeTalkBuildingName
        )
        renderAll(scrollToBottom = true)
    }

    private fun startResidentTalkSession(resident: TownMapAndBuildingEngine.TownResident) {
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        if (curRegId != resident.regionId || freeTalkBuildingId != resident.buildingId) {
            Toast.makeText(
                this,
                "住民と会話するには現地で『${resident.buildingName}』に入館してください",
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }
        freeTalkNpc = null
        freeTalkResident = resident
        freeTalkRegion = db.loadWorldRegions().firstOrNull { it.id == resident.regionId }
        freeTalkBuildingName = resident.buildingName
        activeScenarioId = "resident_${resident.id}"
        state = ScenarioRuntimeState(activeScenarioId)
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)
        state.inDungeonMapMode = false
        isMapPanelVisible = false
        isChoiceDockCollapsed = false

        val cal = RaxiaWorldRepository.loadCalendar(this)
        val timeTag = if (cal.hour >= 18 || cal.hour < 6) "🌙 夜間" else "☀️ 日中"
        state.appendGm(
            "${resident.regionName}・『${resident.buildingName}』の館内にて、${resident.demeanor}である${resident.race}の『${resident.name}』に声をかけました。",
            "🏛 ${resident.buildingName} ｜ $timeTag"
        )
        state.appendNpc(
            name = resident.name,
            title = "${resident.jobTitle}・${resident.race}・${resident.ageLabel}",
            emoji = "🛠",
            colorHex = "#38BDF8",
            speech = resident.greeting
        )
        renderAll(scrollToBottom = true)
    }

    private fun buildResidentChoices(res: TownMapAndBuildingEngine.TownResident): List<ScenarioChoiceOption> = listOf(
        ScenarioChoiceOption(
            "res_work", "🛠", "仕事と施設について聞く",
            "「お仕事中すみません、こちらでは普段どんな業務をされているのですか？」",
            res.jobTitle, "primary"
        ),
        ScenarioChoiceOption(
            "res_town", "🏘", "街の暮らし・様子を聞く",
            "「この街の最近の暮らしぶりや、旅人が知っておくべきことを教えてください」",
            "", "sub"
        ),
        ScenarioChoiceOption(
            "res_vip_rumor", "🗣", "建物や街の人物の噂を聞く",
            "「この施設や街の中で、頼りになる方や気をつけるべき人物の噂はありますか？」",
            "", "sub"
        ),
        ScenarioChoiceOption(
            "res_abyss_check", "🎲", "魔域と街の噂を聞き込む",
            "「最近この周辺で“奈落の魔域”や困り事の噂を耳にしませんでしたか？」",
            "判定", "check"
        ),
        ScenarioChoiceOption(
            "res_leave", "🚪", "会話を終える",
            "「お仕事の合間にありがとうございました！」",
            "", "move"
        )
    )

    private fun handleResidentChoice(
        res: TownMapAndBuildingEngine.TownResident,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit
    ) {
        if (choice.playerSpeechText.isNotBlank()) state.appendPlayer(choice.playerSpeechText)
        val titleStr = "${res.jobTitle}・${res.race}"
        when (choice.id) {
            "res_work" -> {
                state.appendNpc(res.name, titleStr, "🛠", "#38BDF8", res.workTalk)
                renderAll(true)
            }
            "res_town" -> {
                state.appendNpc(res.name, titleStr, "🏘", "#60A5FA", res.townTalk)
                renderAll(true)
            }
            "res_vip_rumor" -> {
                state.appendNpc(res.name, titleStr, "🗣", "#FBBF24", res.rumorOrVipHint)
                renderAll(true)
            }
            "res_abyss_check" -> {
                val reg = freeTalkRegion
                val baseLv = Regex("\\d+").find(reg?.recommendedLv.orEmpty())?.value?.toIntOrNull() ?: 3
                val dc = (baseLv + 7).coerceIn(9, 16)
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "res_rumor_${res.id}",
                        title = "${res.name}からの街角聞き込み（聞き込み判定）",
                        skillKind = CheckSkillKind.GATHER_INFO,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = dc,
                        description = "現場で働く住民から近隣の“奈落の魔域”や街の噂を聞き出します。"
                    )
                ) { checkRes ->
                    state.appendSystem(checkRes.formatChipText(), "聞き込み判定")
                    if (reg != null) {
                        val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(this, reg)
                        if (checkRes.overallSuccess) {
                            val map = RaxiaWorldRepository.loadActiveShallowAbysses(this)
                            map[reg.id] = abyss.copy(isAppraised = true)
                            RaxiaWorldRepository.saveActiveShallowAbysses(this, map)
                            state.appendNpc(
                                res.name, titleStr, "✨", "#34D399",
                                "「そういえば仕事仲間が話していましたが、街の外れで『${abyss.title}』（脅威度 Lv.${abyss.threatLevel}前後 ／ 環境:『${abyss.warpEnvironment}』）が見つかったそうですよ！ 『🕳 魔域』タブから向かえるはずです」"
                            )
                        } else {
                            state.appendNpc(
                                res.name, titleStr, "🗣", "#94A3B8",
                                "「うーん、近郊で『${abyss.title}』という歪みを見かけた噂はあるんですが、詳しい危険度までは分かりません。ギルドか〈悪魔の血盤〉で確かめてみてください」"
                            )
                        }
                    }
                    renderAll(true)
                }
            }
            "res_leave" -> finish()
        }
    }

    private fun buildFreeTalkChoices(npc: WorldNpc): List<ScenarioChoiceOption> =
        NpcConversationEngine.buildChoicesForNpc(
            ctx = this,
            db = db,
            npc = npc,
            region = freeTalkRegion,
            state = state
        )

    private fun promptFreeTalkConnectionDialog(npc: WorldNpc) {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        val wasConversable = NpcConversationEngine.evaluateAccess(this, db, npc, party).status.isConversable
        val tiers = listOfNotNull(
            npc.honorAcquaintance?.let { "顔見知り" to it },
            npc.honorFriend?.let { "友人" to it },
            npc.honorCloseFriend?.let { "貴重な友人" to it }
        )
        if (party.isEmpty() || tiers.isEmpty()) return
        val tierLabels = tiers.map { "${it.first}（消費名誉点: ${it.second}点）" }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle("🤝 ${npc.name} と結ぶ関係段階")
            .setItems(tierLabels) { _, tIdx ->
                val (tName, cost) = tiers[tIdx]
                val pcLabels = party.map { "${it.characterName}（残名誉点: ${it.remainingHonorPoints()}点 / 総名誉:${it.honor}点）" }.toTypedArray()
                StyledChoiceDialog.Builder(this)
                    .setTitle("コネクションを取得するPCを選択")
                    .setItems(pcLabels) { _, pIdx ->
                        val chosenPc = party[pIdx]
                        val (ok, msg) = RaxiaWorldRepository.acquireNpcConnection(this, chosenPc, npc, tName, cost)
                        if (ok) {
                            val freshParty = ScenarioPartyHelper.loadActiveParty(this)
                            state.syncPartySheets(freshParty)
                            state.appendSystem("🤝 $msg", "コネクション成立")
                            val nowEval = NpcConversationEngine.evaluateAccess(this, db, npc, freshParty)
                            if (!wasConversable && nowEval.status.isConversable) {
                                state.appendSystem("🔓 正式な人脈・武勲が確認され、『${npc.fullDisplayName}』との直接対話が解禁されました！", "面会解禁")
                                NpcConversationEngine.initializeConversationSession(this, db, npc, freeTalkRegion, state, freeTalkBuildingName)
                            } else {
                                val line = NpcConversationEngine.buildConnectionAcquiredSpeech(npc, chosenPc.characterName, tName)
                                if (line.isNotBlank()) {
                                    state.appendNpc(npc.fullDisplayName, npc.roleTitle, "🤝", "#34D399", line)
                                } else {
                                    state.appendGm("『${npc.fullDisplayName}』は${chosenPc.characterName}との【$tName】としての誼を確かに認め、今後の協力を約してくれました。", "🤝 人脈締結")
                                }
                            }
                        } else {
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        }
                        renderAll(true)
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun handleFreeTalkChoice(
        npc: WorldNpc,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit
    ) {
        NpcConversationEngine.handleConversationChoice(
            ctx = this,
            db = db,
            npc = npc,
            region = freeTalkRegion,
            state = state,
            choice = choice,
            onRequestCheck = onRequestCheck,
            onOpenScenario = { scenarioId, focusTarget ->
                loadAndStartScenario(scenarioId, focusTarget, npc.fullDisplayName)
            },
            onOpenConnectionDialog = {
                promptFreeTalkConnectionDialog(npc)
            },
            onFinishLeave = { finish() },
            onRefreshAll = { renderAll(true) }
        )
    }

    // =========================================================================
    // 画面全体レンダリング（ヘッダー・パーティHUD・ダンジョン/街区マップ・現代チャット・選択肢ドック）
    // =========================================================================
    private fun renderAll(scrollToBottom: Boolean) {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)

        val npc = freeTalkNpc
        val resident = freeTalkResident
        if (npc != null) {
            val bldShort = freeTalkBuildingName.ifBlank { freeTalkRegion?.name?.substringBefore("（") ?: "館内" }
            tvHeaderTitle.text = "💬 ${npc.fullDisplayName}"
            tvHeaderSub.text = "🏛 $bldShort ｜ " + listOf(npc.roleTitle, npc.race, npc.age).filter { it.isNotBlank() }.joinToString("・")
            currentChoices = buildFreeTalkChoices(npc)
        } else if (resident != null) {
            tvHeaderTitle.text = "🛠 ${resident.name}"
            tvHeaderSub.text = "🏛 ${resident.buildingName} ｜ ${resident.race}・${resident.ageLabel}"
            currentChoices = buildResidentChoices(resident)
        } else {
            when (activeScenarioId) {
                ScenarioSaveRepository.SCENARIO_1_ID -> {
                    tvHeaderTitle.text = "⚔ 魔剣の迷宮〈欠片喰らい〉の冒険"
                    tvHeaderSub.text = Scenario1ShardEaterEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = Scenario1ShardEaterEngine.buildChoices(this, state)
                }
                ScenarioSaveRepository.SCENARIO_2_ID -> {
                    tvHeaderTitle.text = "🌙 夜の目を追え（グランゼール捜査）"
                    tvHeaderSub.text = Scenario2ChaseNightEyeEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = Scenario2ChaseNightEyeEngine.buildChoices(this, state)
                }
                KingsfallScenarioEngine.SCENARIO_KF1_ID -> {
                    tvHeaderTitle.text = "🚂 ラブソングの行方（鉄道の都キングスフォール①）"
                    tvHeaderSub.text = KingsfallScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = KingsfallScenarioEngine.buildChoices(this, state)
                }
                KingsfallScenarioEngine.SCENARIO_KF2_ID -> {
                    tvHeaderTitle.text = "🚇 地下鉄遺跡にて……（鉄道の都キングスフォール②）"
                    tvHeaderSub.text = KingsfallScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = KingsfallScenarioEngine.buildChoices(this, state)
                }
                DemonsLineCampaignEngine.SCENARIO_ID -> {
                    tvHeaderTitle.text = "🐺 デモンズライン ―追憶の守人―"
                    tvHeaderSub.text = DemonsLineCampaignEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = DemonsLineCampaignEngine.buildChoices(this, state)
                }
                ViceCityCampaignEngine.SCENARIO_ID -> {
                    tvHeaderTitle.text = "🏙 悪徳の都ヴァイスシティ ―悪徳の贄―"
                    tvHeaderSub.text = ViceCityCampaignEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = ViceCityCampaignEngine.buildChoices(this, state)
                }
                CyrekodeScenarioEngine.SCENARIO_CYK1_ID -> {
                    tvHeaderTitle.text = "🌟 ガザトオリコに消える（星座の町サイレックオード①）"
                    tvHeaderSub.text = CyrekodeScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = CyrekodeScenarioEngine.buildChoices(this, state)
                }
                CyrekodeScenarioEngine.SCENARIO_CYK2_ID -> {
                    tvHeaderTitle.text = "🪽 サイレックオードを飛ぶ（星座の町サイレックオード②）"
                    tvHeaderSub.text = CyrekodeScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = CyrekodeScenarioEngine.buildChoices(this, state)
                }
                CyrekodeScenarioEngine.SCENARIO_CYK3_ID -> {
                    tvHeaderTitle.text = "📘 星座の町サイレックオード・シナリオソース全4篇"
                    tvHeaderSub.text = CyrekodeScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = CyrekodeScenarioEngine.buildChoices(this, state)
                }
                YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ1_ID -> {
                    tvHeaderTitle.text = "🧭 知られざる天地使いの野望（魔導の学府ユーシズ公式①）"
                    tvHeaderSub.text = YushizAcademyEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = YushizAcademyEngine.buildChoices(this, state)
                }
                YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.LEGACY_YSZ2_ID -> {
                    tvHeaderTitle.text = "🕊 自由の名の下に（魔導の学府ユーシズ公式②）"
                    tvHeaderSub.text = YushizAcademyEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = YushizAcademyEngine.buildChoices(this, state)
                }
                YushizAcademyEngine.SCENARIO_YSZ3_ID -> {
                    tvHeaderTitle.text = "🎓 『七色のマナ』授業判定・ランダム表＆シナリオソース全4篇"
                    tvHeaderSub.text = YushizAcademyEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = YushizAcademyEngine.buildChoices(this, state)
                }
                GriffonRoadCampaignEngine.SCENARIO_ID -> {
                    tvHeaderTitle.text = "🦅 グリフォンロード ―黄金のキャラバン―"
                    tvHeaderSub.text = GriffonRoadCampaignEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = GriffonRoadCampaignEngine.buildChoices(this, state)
                }
                MakajahatDarknessScenarioEngine.SCENARIO_ID -> {
                    tvHeaderTitle.text = "🎭 マカジャハットの闇（ブルライト博物誌公式）"
                    tvHeaderSub.text = MakajahatDarknessScenarioEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = MakajahatDarknessScenarioEngine.buildChoices(this, state)
                }
                BattleMasteryArenaEngine.SCENARIO_ID -> {
                    tvHeaderTitle.text = "🏟 アルフレイムの闘技場（バトルマスタリー公式）"
                    tvHeaderSub.text = BattleMasteryArenaEngine.buildStatusSummaryBanner(this, state)
                    currentChoices = BattleMasteryArenaEngine.buildChoices(this, state)
                }
                else -> {
                    val custom = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == activeScenarioId }
                    tvHeaderTitle.text = "🎭 ${custom?.title ?: "地域イベント"}"
                    tvHeaderSub.text = "推奨Lv.${custom?.recommendedLv ?: "1〜5"} ｜ オープンワールド地域シナリオ"
                    currentChoices = buildCustomScenarioChoices(custom)
                }
            }
        }

        val prevCount = lastRenderedChatCount
        renderPartyHudBar(party)
        renderDungeonMapSection()
        val firstNewMsgView = renderChatTimeline(prevCount)
        renderChoiceDock()
        lastRenderedChatCount = state.chatHistory.size

        if (scrollToBottom) {
            scrollChat.post {
                val targetAnchor = firstNewMsgView ?: inlineChoiceSectionView
                if (targetAnchor != null && prevCount > 0 && state.chatHistory.size > prevCount) {
                    val anchorY = (targetAnchor.top - dp(12)).coerceAtLeast(0)
                    scrollChat.smoothScrollTo(0, anchorY)
                } else {
                    scrollChat.fullScroll(View.FOCUS_DOWN)
                }
            }
        }
    }

    private fun renderPartyHudBar(party: List<CharacterSheet>) {
        containerPartyHud.removeAllViews()
        for (pc in party) {
            val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val tags = st.statusTags().toMutableList()
            if (activeScenarioId == ViceCityCampaignEngine.SCENARIO_ID) {
                val demonPts = state.count("demon_pts_${pc.id}", 0)
                if (demonPts > 0) tags.add("😈魔神化($demonPts)")
            }
            if (activeScenarioId == DemonsLineCampaignEngine.SCENARIO_ID) {
                val fat = DemonsLineCampaignEngine.getFatigue(state, pc.id)
                if (fat > 0) tags.add("😫疲労:${fat}")
            }
            if (activeScenarioId == GriffonRoadCampaignEngine.SCENARIO_ID) {
                val fat = GriffonRoadCampaignEngine.getFatiguePoints(state, pc.id)
                if (fat > 0) tags.add("😫疲労点:${fat}")
            }
            val tagSuffix = if (tags.isEmpty()) "" else " " + tags.joinToString("")
            val lowHp = st.currentHp <= st.maxHp / 3

            val chipBox = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.parseColor(if (lowHp) "#451A1A" else "#1E293B"))
                    setStroke(dp(1), Color.parseColor(if (tags.isNotEmpty()) "#F59E0B" else "#334155"))
                }
                setPadding(dp(5), dp(3), dp(8), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            }
            chipBox.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = this,
                    spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                    sizeDp = 24,
                    bgHex = "#0B1120",
                    borderHex = "#38BDF8"
                ).apply {
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)
                }
            )
            chipBox.addView(TextView(this).apply {
                text = "${pc.characterName}(Lv${pc.adventurerLevel()}) HP:${st.currentHp}/${st.maxHp} MP:${st.currentMp}/${st.maxMp}$tagSuffix"
                textSize = 10.5f
                setTextColor(if (lowHp) Color.parseColor("#FCA5A5") else Color.parseColor("#E2E8F0"))
            })
            containerPartyHud.addView(chipBox)
        }
    }

    private fun renderDungeonMapSection() {
        if (!state.inDungeonMapMode || freeTalkNpc != null) {
            btnToggleMap.visibility = View.GONE
            frameMapPanel.visibility = View.GONE
            return
        }
        btnToggleMap.visibility = View.VISIBLE
        btnToggleMap.text = if (isMapPanelVisible) "🗺 マップ隠す" else "🗺 マップ表示"
        frameMapPanel.visibility = if (isMapPanelVisible) View.VISIBLE else View.GONE

        val party = ScenarioPartyHelper.loadActiveParty(this)
        val floor = when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 緑枠:制圧済 ｜ 隣接部屋タップで移動/調査"
                Scenario1ShardEaterEngine.FLOOR_SPEC
            }
            ScenarioSaveRepository.SCENARIO_2_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 枯れた迷宮 ｜ 隣接区画タップで移動"
                Scenario2ChaseNightEyeEngine.DRIED_LABYRINTH_SPEC
            }
            KingsfallScenarioEngine.SCENARIO_KF1_ID -> {
                tvMapLegend.text = "📍現在地 ｜ キングスフォール環城線＆東西線 ｜ 駅タップで列車移動(15分)"
                KingsfallScenarioEngine.LOVE_SONG_CITY_SPEC
            }
            KingsfallScenarioEngine.SCENARIO_KF2_ID -> {
                tvMapLegend.text = "📍現在地 ｜ アウンガルテン地下鉄遺跡（全20エリア） ｜ 隣接区画タップで移動"
                KingsfallScenarioEngine.SUBWAY_RUINS_SPEC
            }
            DemonsLineCampaignEngine.SCENARIO_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 北西8都市(A〜H)＆8探索エリア(1〜8) ｜ 隣接拠点タップで移動"
                DemonsLineCatalog.DEMONS_LINE_MAP_SPEC
            }
            ViceCityCampaignEngine.SCENARIO_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 6×9街区マップ ｜ 隣接ブロックタップで移動・d66街区発見"
                ViceCityCampaignEngine.buildDynamicFloorSpec(state)
            }
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID -> {
                tvMapLegend.text = "📍現在地 ｜ ガザトオリコ捜査網＆第136支道区地下遺跡（全16エリア） ｜ タップで移動"
                CyrekodeScenarioEngine.floorSpecFor(activeScenarioId)
            }
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID, CyrekodeScenarioEngine.SCENARIO_CYK3_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 浮遊列岩12星空路＆ゴンドラ路線ボード ｜ 星タップでゴンドラ/滑空移動"
                CyrekodeScenarioEngine.floorSpecFor(activeScenarioId)
            }
            YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ1_ID -> {
                tvMapLegend.text = "📍現在地 ｜ “マーテルの坩堝”全13エリア ｜ 隣接区画タップで移動"
                YushizAcademyEngine.floorSpecFor(activeScenarioId)
            }
            YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.LEGACY_YSZ2_ID -> {
                tvMapLegend.text = "📍現在地 ｜ 『七色のマナ』学内捜査網＆第三棟地下研究室"
                YushizAcademyEngine.floorSpecFor(activeScenarioId)
            }
            YushizAcademyEngine.SCENARIO_YSZ3_ID -> {
                tvMapLegend.text = "📍現在地 ｜ ユーシズ5区画・『七色のマナ』＆コロロポッカ4現場"
                YushizAcademyEngine.floorSpecFor(activeScenarioId)
            }
            GriffonRoadCampaignEngine.SCENARIO_ID -> {
                tvMapLegend.text = "📍現在地 ｜ オーレルム地方・黄金のキャラバン全18拠点ルート（OP〜第12話〜最終話）"
                GriffonRoadCampaignEngine.AURELM_CARAVAN_MAP_SPEC
            }
            MakajahatDarknessScenarioEngine.SCENARIO_ID -> {
                tvMapLegend.text = "📍現在地 ｜ マカジャハット王都・捜査街区全10拠点マップ（『マカジャハットの闇』）"
                MakajahatDarknessScenarioEngine.CITY_MAP_SPEC
            }
            BattleMasteryArenaEngine.SCENARIO_ID -> {
                tvMapLegend.text = "📍現在地 ｜ ジニアスタ円形大闘技場＆外縁道場・栄光交換所マップ"
                BattleMasteryArenaEngine.ARENA_MAP_SPEC
            }
            else -> null
        }
        dungeonMapView.floorSpec = floor
        dungeonMapView.currentRoomId = state.currentRoomId
        dungeonMapView.visitedRooms = state.visitedRooms
        dungeonMapView.clearedRooms = state.clearedRooms
        dungeonMapView.unlockedDoors = state.unlockedDoors
        dungeonMapView.discoveredSecrets = state.discoveredSecrets
        dungeonMapView.hasWhiteMap = when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID -> Scenario1ShardEaterEngine.hasWhiteMap(party, state)
            KingsfallScenarioEngine.SCENARIO_KF1_ID, DemonsLineCampaignEngine.SCENARIO_ID -> true
            KingsfallScenarioEngine.SCENARIO_KF2_ID -> state.flag("kf2_r01_checked")
            ViceCityCampaignEngine.SCENARIO_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID, CyrekodeScenarioEngine.SCENARIO_CYK2_ID, CyrekodeScenarioEngine.SCENARIO_CYK3_ID,
            YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.SCENARIO_YSZ3_ID, YushizAcademyEngine.LEGACY_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ2_ID,
            GriffonRoadCampaignEngine.SCENARIO_ID,
            MakajahatDarknessScenarioEngine.SCENARIO_ID -> true
            BattleMasteryArenaEngine.SCENARIO_ID -> true
            else -> false
        }
        dungeonMapView.invalidate()
    }

    private fun buildResidentProfileBanner(res: TownMapAndBuildingEngine.TownResident): View {
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_hero_stage)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val spriteId = PixelArtIconRenderer.resolveForSpeaker(res.name, "${res.jobTitle} ${res.ageLabel}", res.race, res.gender)
        val demo = "${res.jobTitle} · ${res.race} · ${res.gender} · ${res.ageLabel}"
        banner.addView(
            PixelArtIconRenderer.createAvatarImageView(this, spriteId, sizeDp = 52, bgHex = "#090E1A", borderHex = "#38BDF8").apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(10)
                setOnClickListener {
                    PixelArtIconRenderer.showPortraitPreviewDialog(this@GmScenarioActivity, spriteId, res.name, demo)
                }
            }
        )
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = "🏛 ${res.buildingName} ｜ 街の住民（職業:${res.jobTitle}）"
            textSize = 9.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        col.addView(TextView(this).apply {
            text = res.name
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        col.addView(TextView(this).apply {
            text = "$demo ｜ ${res.demeanor}"
            textSize = 10.3f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        banner.addView(col)
        return banner
    }

    private fun buildFreeTalkNpcProfileBanner(npc: WorldNpc): View {
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_hero_stage)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val spriteId = PixelArtIconRenderer.resolveForWorldNpc(npc)
        val demo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" · ")
        banner.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = this,
                spriteId = spriteId,
                sizeDp = 54,
                bgHex = "#090E1A",
                borderHex = if (npc.alignment == "hostile") "#FB7185" else "#38BDF8"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(11)
                setOnClickListener {
                    PixelArtIconRenderer.showPortraitPreviewDialog(this@GmScenarioActivity, spriteId, npc.fullDisplayName, demo)
                }
            }
        )
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val partyNow = ScenarioPartyHelper.loadActiveParty(this)
        val evalNow = NpcConversationEngine.evaluateAccess(this, db, npc, partyNow)
        col.addView(TextView(this).apply {
            val regTitle = freeTalkBuildingName.ifBlank { freeTalkRegion?.name?.substringBefore("（") ?: "街の拠点" }
            val modeText = if (evalNow.status.isConversable) " ｜ ${evalNow.sufficiency.badgeLabel}" else ""
            text = "📍 $regTitle ｜ ${evalNow.badgeLabel}$modeText"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (evalNow.status.isConversable) "#7DD3FC" else "#FDE68A"))
        })
        col.addView(TextView(this).apply {
            text = npc.fullDisplayName
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(2), 0, dp(2))
        })
        if (demo.isNotBlank()) {
            col.addView(TextView(this).apply {
                text = demo
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
            })
        }
        if (npc.specialtyBenefit.isNotBlank()) {
            col.addView(TextView(this).apply {
                text = "★ 人脈恩恵: ${npc.specialtyBenefit}"
                textSize = 10.5f
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(0, dp(3), 0, 0)
            })
        }
        banner.addView(col)
        return banner
    }

    private fun renderChatTimeline(previousCount: Int): View? {
        containerChat.removeAllViews()
        freeTalkNpc?.let { containerChat.addView(buildFreeTalkNpcProfileBanner(it)) }
        freeTalkResident?.let { containerChat.addView(buildResidentProfileBanner(it)) }
        var firstAddedView: View? = null
        state.chatHistory.forEachIndexed { idx, entry ->
            val view = when (entry.role) {
                ChatSpeakerRole.GM_NARRATION -> buildGmNarrationCard(entry)
                ChatSpeakerRole.NPC_LEFT -> buildNpcSpeechBubble(entry)
                ChatSpeakerRole.PLAYER_RIGHT -> buildPlayerSpeechBubble(entry)
                ChatSpeakerRole.SYSTEM_CHIP -> buildSystemChipView(entry)
            }
            containerChat.addView(view)
            // プレイヤー自身が選んだ吹き出しの直後に返ってきた最初のNPC返答/描写へ視線を合わせる
            if (idx >= previousCount && firstAddedView == null && entry.role != ChatSpeakerRole.PLAYER_RIGHT) {
                firstAddedView = view
            }
        }
        return firstAddedView
    }

    private fun buildGmNarrationCard(entry: ScenarioChatEntry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#131C2E"))
                setStroke(dp(1), Color.parseColor("#B45309"))
            }
            setPadding(dp(12), dp(9), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) }
        }
        val badgeLabel = entry.subBadge.ifBlank { "📖 GM描写" }
        card.addView(TextView(this).apply {
            text = badgeLabel
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FBBF24"))
            setPadding(0, 0, 0, dp(3))
        })
        card.addView(TextView(this).apply {
            text = entry.text
            textSize = 12.5f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(Color.parseColor("#F1F5F9"))
        })
        return card
    }

    private fun buildNpcSpeechBubble(entry: ScenarioChatEntry): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
                marginEnd = dp(32)
            }
        }

        val ringHex = entry.avatarColorHex.ifBlank { "#38BDF8" }
        val ringCol = try { Color.parseColor(ringHex) } catch (_: Exception) { Color.parseColor("#38BDF8") }
        val npcSpriteId = freeTalkNpc?.takeIf { target ->
            entry.speakerName == target.fullDisplayName ||
                entry.speakerName == target.name ||
                (entry.speakerName.contains(target.name) && !entry.speakerName.contains("取次ぎ") && !entry.speakerName.contains("鉄扉"))
        }?.let { PixelArtIconRenderer.resolveForWorldNpc(it) }
            ?: freeTalkResident?.takeIf { res ->
                entry.speakerName == res.name || entry.speakerName.contains(res.name)
            }?.let { PixelArtIconRenderer.resolveForSpeaker(it.name, "${it.jobTitle} ${it.ageLabel}", it.race, it.gender) }
            ?: PixelArtIconRenderer.resolveForSpeaker(entry.speakerName, entry.speakerTitle)
        val avatar = PixelArtIconRenderer.createAvatarImageView(
            context = this,
            spriteId = npcSpriteId,
            sizeDp = 52,
            bgHex = "#0F172A",
            borderHex = if (ringHex.startsWith("#")) ringHex else "#38BDF8"
        ).apply {
            (layoutParams as LinearLayout.LayoutParams).apply {
                marginEnd = dp(8)
                topMargin = dp(2)
            }
            setOnClickListener {
                PixelArtIconRenderer.showPortraitPreviewDialog(
                    this@GmScenarioActivity,
                    npcSpriteId,
                    entry.speakerName,
                    entry.speakerTitle
                )
            }
        }
        row.addView(avatar)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLine = if (entry.speakerTitle.isNotBlank()) "${entry.speakerName} ｜ ${entry.speakerTitle}" else entry.speakerName
        col.addView(TextView(this).apply {
            text = titleLine
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ringCol)
            setPadding(dp(4), 0, 0, dp(3))
        })

        val bubble = TextView(this).apply {
            text = entry.text
            textSize = 12.5f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(Color.parseColor("#F8FAFC"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        col.addView(bubble)
        row.addView(col)
        return row
    }

    private fun buildPlayerSpeechBubble(entry: ScenarioChatEntry): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
                marginStart = dp(44)
            }
        }
        wrapper.addView(TextView(this).apply {
            text = entry.speakerName.ifBlank { "プレイヤーの選択" }
            textSize = 10f
            setTextColor(Color.parseColor("#7DD3FC"))
            setPadding(0, 0, dp(4), dp(2))
        })
        wrapper.addView(TextView(this).apply {
            text = entry.text
            textSize = 12.5f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#0284C7"))
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
        })
        return wrapper
    }

    private fun buildSystemChipView(entry: ScenarioChatEntry): View {
        val txt = entry.text
        val (bgHex, borderHex, textHex) = when {
            txt.contains("🏆") || txt.contains("✨") || txt.contains("成功") || txt.contains("獲得") || txt.contains("達成") ->
                Triple("#082F28", "#10B981", "#A7F3D0")
            txt.contains("💥") || txt.contains("❌") || txt.contains("☠") || txt.contains("⚠") || txt.contains("😈") ->
                Triple("#3B1219", "#F43F5E", "#FECDD3")
            else ->
                Triple("#1E2433", "#F59E0B", "#FDE68A")
        }
        return TextView(this).apply {
            text = if (entry.subBadge.isNotBlank()) "【${entry.subBadge}】\n${entry.text}" else entry.text
            textSize = 11.2f
            setLineSpacing(dp(1).toFloat(), 1f)
            setTextColor(Color.parseColor(textHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(1), Color.parseColor(borderHex))
            }
            setPadding(dp(11), dp(7), dp(11), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(10)
                marginEnd = dp(10)
                bottomMargin = dp(8)
            }
        }
    }

    private fun shortChoiceBadge(opt: ScenarioChoiceOption): String {
        return when {
            opt.accentStyle == "combat" -> "戦闘"
            opt.accentStyle == "check" -> "判定"
            opt.id == "ft_make_connection" -> "名誉"
            opt.id.startsWith("ft_goto_scenario") -> "本編"
            opt.subHint.length in 1..10 -> opt.subHint
            else -> ""
        }
    }

    private fun isQuickLeaveChoice(opt: ScenarioChoiceOption): Boolean {
        return opt.id in setOf("ft_leave", "res_leave") ||
            opt.label == "会話を終える" ||
            opt.label.startsWith("会話を終えて")
    }

    private fun buildTouchChoiceButtonRow(
        opt: ScenarioChoiceOption,
        minHeightDp: Int,
        bottomMarginDp: Int,
        textSp: Float,
        onClick: () -> Unit
    ): View {
        val (bgHex, pressedHex, strokeHex, tagBgHex) = when (opt.accentStyle) {
            "combat" -> listOf("#35131B", "#541E28", "#EF4444", "#7F1D1D")
            "check" -> listOf("#122B4A", "#1C3F6B", "#38BDF8", "#0C4A6E")
            "move" -> listOf("#172234", "#24344E", "#64748B", "#334155")
            "warn" -> listOf("#30200E", "#4A3114", "#F59E0B", "#78350F")
            "sub" -> listOf("#152033", "#22324F", "#475B82", "#1E293B")
            else -> listOf("#102C47", "#194168", "#38BDF8", "#075985")
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(minHeightDp)
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                this@GmScenarioActivity,
                bgHex,
                pressedHex,
                strokeHex,
                cornerDp = 11,
                strokeWidthDp = 1
            )
            setPadding(dp(13), dp(10), dp(11), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (bottomMarginDp > 0) bottomMargin = dp(bottomMarginDp)
            }
            setOnClickListener { onClick() }
        }

        row.addView(TextView(this).apply {
            text = opt.categoryIcon.ifBlank { "•" }
            textSize = 15f
            setPadding(0, 0, dp(10), 0)
        })

        row.addView(TextView(this).apply {
            text = opt.label
            textSize = textSp
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        val shortTag = shortChoiceBadge(opt)
        if (shortTag.isNotBlank()) {
            row.addView(TextView(this).apply {
                text = shortTag
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E2E8F0"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(7).toFloat()
                    setColor(Color.parseColor(tagBgHex))
                }
                setPadding(dp(7), dp(3), dp(7), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            })
        }

        row.addView(TextView(this).apply {
            text = "›"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
            setPadding(dp(7), 0, dp(2), 0)
        })

        return row
    }

    private fun showChoiceBottomSheetDialog() {
        if (isFinishing || isDestroyed || currentChoices.isEmpty()) return
        activeChoiceSheetDialog?.dismiss()

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(20).toFloat(), dp(20).toFloat(),
                    dp(20).toFloat(), dp(20).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(Color.parseColor("#0B1324"))
                setStroke(dp(1), Color.parseColor("#2A4365"))
            }
            setPadding(dp(14), dp(10), dp(14), dp(18))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // ドラッグハンドルバー
        root.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(99).toFloat()
                setColor(Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
        })

        // シートヘッダー（件数＋閉じるピルボタン）
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        headerRow.addView(TextView(this).apply {
            text = "💬 返答・行動を選択（全${currentChoices.size}件）"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(TextView(this).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headerRow)

        val maxSheetScrollHeight = (resources.displayMetrics.heightPixels * 0.72f).toInt()
        val listScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        currentChoices.forEachIndexed { idx, opt ->
            listBox.addView(
                buildTouchChoiceButtonRow(
                    opt = opt,
                    minHeightDp = 52,
                    bottomMarginDp = if (idx < currentChoices.lastIndex) 8 else 2,
                    textSp = 13.6f
                ) {
                    dialog.dismiss()
                    onPlayerChoiceSelected(opt)
                }
            )
        }
        listScroll.addView(listBox)
        root.addView(listScroll)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
            if (bottomSheet != null) {
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.peekHeight = maxSheetScrollHeight
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.setOnDismissListener {
            if (activeChoiceSheetDialog === dialog) {
                activeChoiceSheetDialog = null
            }
        }
        activeChoiceSheetDialog = dialog
        dialog.show()
    }

    private fun renderChoiceDock() {
        containerChoices.removeAllViews()
        inlineChoiceSectionView = null

        if (currentChoices.isEmpty()) {
            rowChoiceDockHeader.visibility = View.VISIBLE
            tvChoicePrompt.text = "💬 選択可能な行動はありません"
            tvChoiceDockToggle.visibility = View.GONE
            scrollChoices.visibility = View.GONE
            return
        }

        // 選択肢が4件以上ある場合：画面占有率を極小に保ちつつ誤タップをゼロにするため、
        // 下部には押しやすい50dpトリガーバー（＋退出ショートカット）のみを表示し、タップでゆったりしたボトムシートを開く
        if (currentChoices.size >= 4) {
            rowChoiceDockHeader.visibility = View.GONE
            scrollChoices.visibility = View.VISIBLE
            val lp = scrollChoices.layoutParams
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            scrollChoices.layoutParams = lp

            val barRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(2)
                    bottomMargin = dp(2)
                }
            }

            val openSheetBtn = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                minimumHeight = dp(50)
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    this@GmScenarioActivity,
                    "#0369A1",
                    "#075985",
                    "#38BDF8",
                    cornerDp = 12,
                    strokeWidthDp = 1
                )
                setPadding(dp(14), dp(10), dp(14), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { showChoiceBottomSheetDialog() }
            }
            openSheetBtn.addView(TextView(this).apply {
                text = "💬 返答・行動を選ぶ（全${currentChoices.size}件） ▲"
                textSize = 13.5f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            barRow.addView(openSheetBtn)

            val quickLeave = currentChoices.lastOrNull { isQuickLeaveChoice(it) }
            if (quickLeave != null) {
                val leaveBtn = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumHeight = dp(50)
                    background = StyledChoiceDialog.buildSelectableCardDrawable(
                        this@GmScenarioActivity,
                        "#1E293B",
                        "#334155",
                        "#64748B",
                        cornerDp = 12,
                        strokeWidthDp = 1
                    )
                    setPadding(dp(13), dp(10), dp(13), dp(10))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(8) }
                    setOnClickListener { onPlayerChoiceSelected(quickLeave) }
                }
                leaveBtn.addView(TextView(this).apply {
                    text = "🚪 終える"
                    textSize = 12.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E2E8F0"))
                })
                barRow.addView(leaveBtn)
            }

            containerChoices.addView(barRow)
            return
        }

        // 選択肢が1〜3件の場合：直接48dpの押しやすいボタンとして表示（折りたたみも可能）
        rowChoiceDockHeader.visibility = View.VISIBLE
        tvChoiceDockToggle.visibility = View.VISIBLE
        if (isChoiceDockCollapsed) {
            tvChoicePrompt.text = "💬 返答・行動を選択（${currentChoices.size}件 ｜ タップして開く）"
            tvChoiceDockToggle.text = "▲ 開く"
            scrollChoices.visibility = View.GONE
            return
        }

        tvChoicePrompt.text = "💬 返答・行動を選択（${currentChoices.size}件）"
        tvChoiceDockToggle.text = "▼ 隠す"
        scrollChoices.visibility = View.VISIBLE

        val lp = scrollChoices.layoutParams
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
        scrollChoices.layoutParams = lp

        currentChoices.forEachIndexed { idx, opt ->
            containerChoices.addView(
                buildTouchChoiceButtonRow(
                    opt = opt,
                    minHeightDp = 48,
                    bottomMarginDp = if (idx < currentChoices.lastIndex) 7 else 0,
                    textSp = 13.0f
                ) {
                    onPlayerChoiceSelected(opt)
                }
            )
        }
    }

    private fun onPlayerChoiceSelected(choice: ScenarioChoiceOption) {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        val requestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit = { spec, cb ->
            ActionCheckResolver.promptAndExecuteCheck(this, spec, party, state) { res ->
                cb(res)
                if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                renderAll(scrollToBottom = true)
            }
        }
        val requestBattle: (ScenarioBattleSpec) -> Unit = { battleSpec ->
            launchScenarioBattle(battleSpec)
        }
        val onUpdated = {
            if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
            renderAll(scrollToBottom = true)
        }

        val resident = freeTalkResident
        if (resident != null) {
            handleResidentChoice(resident, choice, requestCheck)
            return
        }
        val npc = freeTalkNpc
        if (npc != null) {
            handleFreeTalkChoice(npc, choice, requestCheck)
            return
        }

        when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID ->
                Scenario1ShardEaterEngine.handleChoice(this, state, choice, requestCheck, requestBattle, onUpdated)
            ScenarioSaveRepository.SCENARIO_2_ID ->
                Scenario2ChaseNightEyeEngine.handleChoice(this, state, choice, requestCheck, requestBattle, onUpdated)
            KingsfallScenarioEngine.SCENARIO_KF1_ID, KingsfallScenarioEngine.SCENARIO_KF2_ID ->
                KingsfallScenarioEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onUiUpdated = onUpdated,
                    onExitToWorldMap = { destRegionId -> navigateToWorldMapRegion(destRegionId) }
                )
            DemonsLineCampaignEngine.SCENARIO_ID ->
                DemonsLineCampaignEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onUiUpdated = onUpdated,
                    onExitToWorldMap = { destRegionId -> navigateToWorldMapRegion(destRegionId) }
                )
            ViceCityCampaignEngine.SCENARIO_ID ->
                ViceCityCampaignEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onUiUpdated = onUpdated,
                    onExitToWorldMap = { destRegionId -> navigateToWorldMapRegion(destRegionId) }
                )
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK3_ID ->
                CyrekodeScenarioEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onNavigateWorldMap = { navigateToWorldMapRegion("ursila_cyrekode") },
                    onUpdated = onUpdated
                )
            YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.SCENARIO_YSZ3_ID, YushizAcademyEngine.LEGACY_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ2_ID ->
                YushizAcademyEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onNavigateWorldMap = { navigateToWorldMapRegion("bullight_yushiz") },
                    onUpdated = onUpdated
                )
            GriffonRoadCampaignEngine.SCENARIO_ID ->
                GriffonRoadCampaignEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onNavigateWorldMap = { navigateToWorldMapRegion(RaxiaWorldRepository.getCurrentPartyRegionId(this)) },
                    onUpdated = onUpdated
                )
            MakajahatDarknessScenarioEngine.SCENARIO_ID ->
                MakajahatDarknessScenarioEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onNavigateWorldMap = { navigateToWorldMapRegion("bullight_makajahat") },
                    onUpdated = onUpdated
                )
            BattleMasteryArenaEngine.SCENARIO_ID ->
                BattleMasteryArenaEngine.handleChoice(
                    context = this,
                    state = state,
                    choice = choice,
                    onRequestCheck = requestCheck,
                    onRequestBattle = requestBattle,
                    onNavigateWorldMap = { navigateToWorldMapRegion(RaxiaWorldRepository.getCurrentPartyRegionId(this)) },
                    onUpdated = onUpdated
                )
            else ->
                handleCustomScenarioChoice(choice, requestCheck, requestBattle, onUpdated)
        }
    }

    private fun handleMapRoomTap(tapped: DungeonRoomNode) {
        if (tapped.id == state.currentRoomId) {
            Toast.makeText(this, "現在地: [${tapped.code}] ${tapped.name}", Toast.LENGTH_SHORT).show()
            return
        }
        val match = currentChoices.firstOrNull { opt ->
            opt.id == "move_${tapped.id}" ||
                opt.id == "s2_glide_${tapped.id}" ||
                opt.id == "s2_flyup_${tapped.id}" ||
                opt.id == "s2_gondola_${tapped.id}" ||
                (tapped.id == "S_GAZATO" && opt.id == "s2_gondola_return") ||
                opt.id == "vc_move_${tapped.id}" ||
                opt.id == "dl_move_${tapped.id.removePrefix("DL")}" ||
                (tapped.id == "P1" && opt.id in setOf("move_P1_via_pit", "warp_to_P1")) ||
                (tapped.id == "P2" && opt.id in setOf("move_P2_from_O", "warp_to_P2")) ||
                (tapped.id == "D" && state.currentRoomId == "B" && opt.id == "unlock_door_2") ||
                (tapped.id == "G" && state.currentRoomId == "B" && opt.id == "unlock_door_3") ||
                (tapped.id == "L" && state.currentRoomId == "D" && opt.id == "star_door_5") ||
                (tapped.id == "K" && state.currentRoomId == "J" && opt.id == "star_door_13") ||
                (tapped.id == "B2F" && state.currentRoomId == "P2" && opt.id == "star_door_17") ||
                (tapped.id == "O" && state.currentRoomId == "N" && opt.id == "n_stealth_to_O")
        }
        if (match != null) {
            onPlayerChoiceSelected(match)
        } else {
            Toast.makeText(this, "[${tapped.code}] ${tapped.name}（隣接区画から順番に移動できます）", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchScenarioBattle(spec: ScenarioBattleSpec) {
        state.pendingBattleId = spec.battleId
        ScenarioSaveRepository.saveState(this, state)

        val battleRegionId = when (activeScenarioId) {
            KingsfallScenarioEngine.SCENARIO_KF1_ID, KingsfallScenarioEngine.SCENARIO_KF2_ID -> "dorden_kingsfall"
            DemonsLineCampaignEngine.SCENARIO_ID -> "kolgana_kurzholm"
            ViceCityCampaignEngine.SCENARIO_ID -> "kolgana_vice_city"
            ScenarioSaveRepository.SCENARIO_1_ID, ScenarioSaveRepository.SCENARIO_2_ID -> "bullight_granzale"
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK3_ID -> "ursila_cyrekode"
            YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.SCENARIO_YSZ3_ID, YushizAcademyEngine.LEGACY_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ2_ID -> "bullight_yushiz"
            MakajahatDarknessScenarioEngine.SCENARIO_ID -> "bullight_makajahat"
            GriffonRoadCampaignEngine.SCENARIO_ID,
            BattleMasteryArenaEngine.SCENARIO_ID -> RaxiaWorldRepository.getCurrentPartyRegionId(this)
            else -> ScenarioSaveRepository.loadCustomScenarios(db)
                .firstOrNull { it.id == activeScenarioId }?.regionId ?: RaxiaWorldRepository.getCurrentPartyRegionId(this)
        }

        val payload = WorldCombatPayload(
            sourceKind = "scenario_battle",
            referenceId = spec.battleId,
            title = spec.title,
            regionId = battleRegionId,
            monsterIds = spec.monsters,
            swordShardsOnLeader = spec.leaderSwordShards
        )
        val intent = Intent(this, CombatActivity::class.java)
            .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
            .putExtra(CombatActivity.EXTRA_SCENARIO_BATTLE_JSON, spec.toJsonString(state.pcStatuses))
        scenarioBattleLauncher.launch(intent)
    }

    private fun dispatchBattleFinished(battleId: String, victory: Boolean, defeatedLvSum: Int, bossCapturedAlive: Boolean? = null) {
        when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID ->
                Scenario1ShardEaterEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            ScenarioSaveRepository.SCENARIO_2_ID ->
                Scenario2ChaseNightEyeEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            KingsfallScenarioEngine.SCENARIO_KF1_ID, KingsfallScenarioEngine.SCENARIO_KF2_ID ->
                KingsfallScenarioEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            DemonsLineCampaignEngine.SCENARIO_ID ->
                DemonsLineCampaignEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            ViceCityCampaignEngine.SCENARIO_ID ->
                ViceCityCampaignEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum) { destReg ->
                    navigateToWorldMapRegion(destReg)
                }
            CyrekodeScenarioEngine.SCENARIO_CYK1_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK2_ID,
            CyrekodeScenarioEngine.SCENARIO_CYK3_ID ->
                CyrekodeScenarioEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            YushizAcademyEngine.SCENARIO_YSZ1_ID, YushizAcademyEngine.SCENARIO_YSZ2_ID, YushizAcademyEngine.SCENARIO_YSZ3_ID, YushizAcademyEngine.LEGACY_YSZ1_ID, YushizAcademyEngine.LEGACY_YSZ2_ID ->
                YushizAcademyEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum, bossCapturedAlive)
            GriffonRoadCampaignEngine.SCENARIO_ID ->
                GriffonRoadCampaignEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum, bossCapturedAlive)
            MakajahatDarknessScenarioEngine.SCENARIO_ID ->
                MakajahatDarknessScenarioEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            BattleMasteryArenaEngine.SCENARIO_ID ->
                BattleMasteryArenaEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            else ->
                onCustomBattleFinished(battleId, victory, defeatedLvSum)
        }
    }

    // =========================================================================
    // 🎒 探索サポートメニュー（回復ポーション・治癒魔法・ヴァイスシティ特製薬・地域内切替）
    // =========================================================================
    private fun showExplorationSupportDialog() {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)

        val potions = ScenarioPartyHelper.countItem(party, "itm_healing_potion", "ヒーリングポーション")
        val herbs = ScenarioPartyHelper.countItem(party, "itm_lifesaving_grass", "救命草")
        val manaHerbs = ScenarioPartyHelper.countItem(party, "itm_magic_herb", "魔香草")
        val raychenHerbs = ScenarioPartyHelper.countItem(party, "vc_raychen_herb", "レイチェン特製救命草")
        val raychenMana = ScenarioPartyHelper.countItem(party, "vc_raychen_mana_herb", "レイチェン特製魔香草")
        val expDrug19 = ScenarioPartyHelper.countItem(party, "vc_exp_drug_19", "実験薬19号")
        val antidotePot = ScenarioPartyHelper.countItem(party, "vc_antidote_potion", "アンチドーテポーション")
        val mushrooms = ScenarioPartyHelper.countItem(party, "grz_medicinal_mushroom", "薬用キノコ")
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")
        val nomariFatigue = ScenarioPartyHelper.countItem(party, "dl_itm_nomari_fatigue", "ノマリの疲労回復薬")
        val fairyPrincessGems = ScenarioPartyHelper.countItem(party, "dl_itm_fairy_princess_gem", "妖精姫の宝石")
        val pocketHeaters = ScenarioPartyHelper.countItem(party, "cyk_itm_pocket_heater", "ポケットヒーター")
        val troutSmokes = ScenarioPartyHelper.countItem(party, "cyk_itm_frozen_trout_smoke", "氷結トラウトスモーク")
        val windFeathers = ScenarioPartyHelper.countItem(party, "cyk_itm_wind_feather", "風読みの羽")

        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (pocketHeaters > 0) {
            actions.add("🔥 ◆〈ポケットヒーター〉を起動（3時間・-10℃防寒＆水・氷属性被ダメージ-1）［所持:${pocketHeaters}個］" to {
                promptTargetPc("ポケットヒーターを起動する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "cyk_itm_pocket_heater", "ポケットヒーター", 1)) {
                        val updatedNote = if (pc.statusEffectNote.contains("[ポケットヒーター]")) pc.statusEffectNote else "${pc.statusEffectNote} [ポケットヒーター]".trim()
                        com.example.sw25floating.character.CharacterRepository.upsert(this, pc.copy(statusEffectNote = updatedNote))
                        state.appendSystem("🔥 ${pc.characterName} が◆〈ポケットヒーター〉を起動！（3時間、水・氷属性被ダメージ自動-1点）", "防寒起動")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (troutSmokes > 0) {
            actions.add("🐟 〈氷結トラウトスモーク〉を食べる（1時間・冷気/水・氷への生命抵抗+1）［所持:${troutSmokes}個］" to {
                promptTargetPc("氷結トラウトスモークを食べる対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "cyk_itm_frozen_trout_smoke", "氷結トラウトスモーク", 1)) {
                        val updatedNote = if (pc.statusEffectNote.contains("[氷結トラウト]")) pc.statusEffectNote else "${pc.statusEffectNote} [氷結トラウト]".trim()
                        com.example.sw25floating.character.CharacterRepository.upsert(this, pc.copy(statusEffectNote = updatedNote))
                        state.appendSystem("🐟 ${pc.characterName} が〈氷結トラウトスモーク〉を食事！（1時間、寒さ・水・氷への生命抵抗力判定+1）", "食事効果")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (windFeathers > 0) {
            actions.add("🪶 ◆〈風読みの羽〉を使用（3時間・天候予測＆飛行騎乗判定+1）［所持:${windFeathers}個］" to {
                promptTargetPc("風読みの羽を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "cyk_itm_wind_feather", "風読みの羽", 1)) {
                        state.setFlag("cyk_wind_feather_active", true)
                        state.appendSystem("🪶 ${pc.characterName} が◆〈風読みの羽〉を使用！（3時間、天候予測判定＆飛行状態での騎乗判定+1）", "空路補助")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (nomariFatigue > 0) {
            actions.add("🧪 〈ノマリの疲労回復薬〉で疲労度を1段階回復（所持:${nomariFatigue}個）" to {
                promptTargetPc("ノマリの疲労回復薬を服用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "dl_itm_nomari_fatigue", "ノマリの疲労回復薬", 1)) {
                        val curFat = DemonsLineCampaignEngine.getFatigue(state, pc.id)
                        val nextFat = (curFat - 1).coerceAtLeast(0)
                        state.setCount("dl_fatigue_${pc.id}", nextFat)
                        state.appendSystem("🧪 ${pc.characterName} が〈ノマリの疲労回復薬〉を服用し、疲労度が ${curFat} ➔ ${nextFat} に回復しました！", "疲労回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (fairyPrincessGems > 0) {
            actions.add("💎 〈妖精姫の宝石〉を砕く（HP・MP全回復＆状態異常解除＆疲労度0！）［所持:${fairyPrincessGems}個］" to {
                promptTargetPc("妖精姫の宝石を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "dl_itm_fairy_princess_gem", "妖精姫の宝石", 1)) {
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        state.pcStatuses[pc.id] = cur.copy(
                            currentHp = cur.maxHp,
                            currentMp = cur.maxMp,
                            hasPoisonDebuff = false,
                            hasRotLungDisease = false,
                            hasWraithCurse = false
                        )
                        state.setCount("dl_fatigue_${pc.id}", 0)
                        state.appendSystem("💎 〈妖精姫の宝石〉が眩い光を放ち、${pc.characterName} のHP・MPが全回復、状態異常と疲労度が完全解消されました！", "妖精姫の奇跡")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (potions > 0) {
            actions.add("🧪 〈ヒーリングポーション〉でHP回復（所持:${potions}本）" to {
                promptTargetPc("ヒーリングポーションを使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "itm_healing_potion", "ヒーリングポーション", 1)) {
                        val bestRanger = party.maxOfOrNull { if (it.skillLevel("lvRan") > 0) it.skillLevel("lvRan") + it.intB() else 0 } ?: 0
                        val roll = ratingCalculator.calculate(20, 13, bestRanger)
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextHp = (cur.currentHp + roll.totalDamage).coerceAtMost(cur.maxHp)
                        state.pcStatuses[pc.id] = cur.copy(currentHp = nextHp)
                        state.appendSystem("🧪 ${pc.characterName} に〈ヒーリングポーション〉を使用！HP +${roll.totalDamage} 回復（${nextHp}/${cur.maxHp}）", "HP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (raychenHerbs > 0) {
            actions.add("🌿 〈レイチェン特製救命草〉でHP回復［威力10+5+レンジャー器用］（所持:${raychenHerbs}個）" to {
                promptTargetPc("レイチェン特製救命草を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "vc_raychen_herb", "レイチェン特製救命草", 1)) {
                        val bestRanger = party.maxOfOrNull { if (it.skillLevel("lvRan") > 0) it.skillLevel("lvRan") + it.dexB() else 0 } ?: 0
                        val roll = ratingCalculator.calculate(10, 13, bestRanger + 5)
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextHp = (cur.currentHp + roll.totalDamage).coerceAtMost(cur.maxHp)
                        state.pcStatuses[pc.id] = cur.copy(currentHp = nextHp)
                        state.appendSystem("🌿 ${pc.characterName} に〈レイチェン特製救命草〉を使用！HP +${roll.totalDamage} 回復（${nextHp}/${cur.maxHp}）", "特製HP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (herbs > 0) {
            actions.add("🌿 〈救命草〉でHP回復［威力10+レンジャー器用］（所持:${herbs}個）" to {
                promptTargetPc("救命草を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "itm_lifesaving_grass", "救命草", 1)) {
                        val bestRanger = party.maxOfOrNull { if (it.skillLevel("lvRan") > 0) it.skillLevel("lvRan") + it.dexB() else 0 } ?: 0
                        val roll = ratingCalculator.calculate(10, 13, bestRanger)
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextHp = (cur.currentHp + roll.totalDamage).coerceAtMost(cur.maxHp)
                        state.pcStatuses[pc.id] = cur.copy(currentHp = nextHp)
                        state.appendSystem("🌿 ${pc.characterName} に〈救命草〉を使用！HP +${roll.totalDamage} 回復（${nextHp}/${cur.maxHp}）", "HP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (expDrug19 > 0) {
            actions.add("💉 〈実験薬19号〉でHP 20点即効回復（所持:${expDrug19}本）" to {
                promptTargetPc("実験薬19号を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "vc_exp_drug_19", "実験薬19号", 1)) {
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextHp = (cur.currentHp + 20).coerceAtMost(cur.maxHp)
                        state.pcStatuses[pc.id] = cur.copy(currentHp = nextHp)
                        state.appendSystem("💉 ${pc.characterName} に〈実験薬19号〉を使用！HP +20 回復（${nextHp}/${cur.maxHp}）", "HP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (raychenMana > 0) {
            actions.add("💠 〈レイチェン特製魔香草〉でMP回復［威力0+3+レンジャー器用］（所持:${raychenMana}個）" to {
                promptTargetPc("レイチェン特製魔香草を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "vc_raychen_mana_herb", "レイチェン特製魔香草", 1)) {
                        val bestRanger = party.maxOfOrNull { if (it.skillLevel("lvRan") > 0) it.skillLevel("lvRan") + it.dexB() else 0 } ?: 0
                        val roll = ratingCalculator.calculate(0, 13, bestRanger + 3)
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextMp = (cur.currentMp + roll.totalDamage).coerceAtMost(cur.maxMp)
                        state.pcStatuses[pc.id] = cur.copy(currentMp = nextMp)
                        state.appendSystem("💠 ${pc.characterName} に〈レイチェン特製魔香草〉を使用！MP +${roll.totalDamage} 回復（${nextMp}/${cur.maxMp}）", "特製MP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (manaHerbs > 0) {
            actions.add("💠 〈魔香草〉でMP回復［威力0+レンジャー器用］（所持:${manaHerbs}個）" to {
                promptTargetPc("魔香草を使用する対象", party) { pc ->
                    if (ScenarioPartyHelper.consumeItem(this, "itm_magic_herb", "魔香草", 1)) {
                        val bestRanger = party.maxOfOrNull { if (it.skillLevel("lvRan") > 0) it.skillLevel("lvRan") + it.dexB() else 0 } ?: 0
                        val roll = ratingCalculator.calculate(0, 13, bestRanger)
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextMp = (cur.currentMp + roll.totalDamage).coerceAtMost(cur.maxMp)
                        state.pcStatuses[pc.id] = cur.copy(currentMp = nextMp)
                        state.appendSystem("💠 ${pc.characterName} に〈魔香草〉を使用！MP +${roll.totalDamage} 回復（${nextMp}/${cur.maxMp}）", "MP回復")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        if (antidotePot > 0 && party.any { state.pcStatuses[it.id]?.let { s -> s.hasPoisonDebuff || s.hasRotLungDisease } == true }) {
            actions.add("🧴 〈アンチドーテポーション〉で毒・病気を中和（所持:${antidotePot}本）" to {
                promptTargetPc("毒を中和する対象", party) { target ->
                    if (ScenarioPartyHelper.consumeItem(this, "vc_antidote_potion", "アンチドーテポーション", 1)) {
                        val cur = state.pcStatuses[target.id] ?: PcScenarioStatus.fromSheet(target)
                        state.pcStatuses[target.id] = cur.copy(hasPoisonDebuff = false, hasRotLungDisease = false)
                        state.appendSystem("🧴 ${target.characterName} に〈アンチドーテポーション〉を使用し、毒・病気状態を解除しました！", "解毒完了")
                        if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        // 回復魔法（キュア・ウーンズ / アース・ヒール / ウィスパーヒール等）
        val healers = party.filter {
            (it.skillLevel("lvPri") >= 2 || it.skillLevel("lvCon") >= 2 || it.skillLevel("lvFai") >= 2 || it.skillLevel("lvDru") >= 2) &&
                (state.pcStatuses[it.id]?.currentMp ?: it.maxMp()) >= 3
        }
        for (h in healers) {
            actions.add("✨ ${h.characterName} の回復魔法で仲間を治療（消費MP3）" to {
                promptTargetPc("${h.characterName} の回復魔法の対象", party) { target ->
                    val magKey = listOf("lvPri", "lvFai", "lvCon", "lvDru").maxByOrNull { h.skillLevel(it) } ?: "lvPri"
                    val pwr = h.magicPower(magKey)
                    ScenarioPartyHelper.applyMpLossToPc(state, h, 3)
                    val healAmt = ratingCalculator.calculate(10, 13, pwr).totalDamage.coerceAtLeast(pwr + 3)
                    val cur = state.pcStatuses[target.id] ?: PcScenarioStatus.fromSheet(target)
                    val nextHp = (cur.currentHp + healAmt).coerceAtMost(cur.maxHp)
                    state.pcStatuses[target.id] = cur.copy(currentHp = nextHp)
                    state.appendSystem("✨ ${h.characterName} の治癒魔法（MP-3）！${target.characterName} のHPが +${healAmt} 回復（${nextHp}/${cur.maxHp}）", "魔法治療")
                    if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                    renderAll(false)
                }
            })
        }

        // 病気・毒・呪い治療魔法
        val priestsLv3 = party.filter { it.skillLevel("lvPri") >= 3 && (state.pcStatuses[it.id]?.currentMp ?: 0) >= 4 }
        if (priestsLv3.isNotEmpty() && party.any { state.pcStatuses[it.id]?.let { s -> s.hasRotLungDisease || s.hasPoisonDebuff || s.hasWraithCurse } == true }) {
            val caster = priestsLv3.first()
            actions.add("⛪ ${caster.characterName} の神聖魔法で腐肺病・毒・呪いを浄化（消費MP4）" to {
                promptTargetPc("状態異常を浄化する対象", party) { target ->
                    ScenarioPartyHelper.applyMpLossToPc(state, caster, 4)
                    val cur = state.pcStatuses[target.id] ?: PcScenarioStatus.fromSheet(target)
                    state.pcStatuses[target.id] = cur.copy(hasRotLungDisease = false, hasPoisonDebuff = false, hasWraithCurse = false)
                    state.appendSystem("⛪ ${caster.characterName} の浄化魔法（MP-4）により ${target.characterName} の状態異常がすべて解除されました！", "状態異常解除")
                    if (freeTalkNpc == null && freeTalkResident == null) ScenarioSaveRepository.saveState(this, state)
                    renderAll(false)
                }
            })
        }

        // シナリオ1で『迷宮の案内人』に出会っている場合、迷宮内どこでも呼出可能（Book p.56準拠）
        if (activeScenarioId == ScenarioSaveRepository.SCENARIO_1_ID &&
            state.inDungeonMapMode &&
            (state.flag("met_labyrinth_guide") || "D" in state.visitedRooms)
        ) {
            actions.add("⚔ 『迷宮の案内人』を呼び出す（所持〈剣のかけら〉:${shards}個）" to {
                Scenario1ShardEaterEngine.showLabyrinthGuideDialog(this, state) {
                    ScenarioSaveRepository.saveState(this, state)
                    renderAll(true)
                }
            })
        }

        if (mushrooms > 0 && party.any { state.pcStatuses[it.id]?.hasRotLungDisease == true }) {
            actions.add("🍄 〈薬用キノコ〉を1個食べて腐肺病の進行を抑える（所持:${mushrooms}個）" to {
                promptTargetPc("薬用キノコを食べる対象", party) { target ->
                    if (ScenarioPartyHelper.consumeItem(this, "grz_medicinal_mushroom", "薬用キノコ", 1)) {
                        val cur = state.pcStatuses[target.id] ?: PcScenarioStatus.fromSheet(target)
                        state.pcStatuses[target.id] = cur.copy(ateMushroomToday = true)
                        state.appendSystem("🍄 ${target.characterName} は〈薬用キノコ〉を摂取し、腐肺病の進行抵抗に+2ボーナスを得ました！", "薬用キノコ")
                        ScenarioSaveRepository.saveState(this, state)
                        renderAll(false)
                    }
                }
            })
        }

        // 街拠点（非ダンジョン または ヴァイスシティ新市街地 FIXED_A）にいる間はキャラクター成長・店舗へアクセス可能
        val isCyrekodeTownHub = (activeScenarioId == CyrekodeScenarioEngine.SCENARIO_CYK1_ID && state.currentRoomId in setOf("C_STREET", "C_CYREK", "C_CENTRAL", "C_B137")) ||
            (activeScenarioId in setOf(CyrekodeScenarioEngine.SCENARIO_CYK2_ID, CyrekodeScenarioEngine.SCENARIO_CYK3_ID) && state.currentRoomId != "S_JOREN")
        val isSafeTownHub = !state.inDungeonMapMode ||
            (activeScenarioId == ViceCityCampaignEngine.SCENARIO_ID && state.currentRoomId == "FIXED_A") ||
            activeScenarioId == BattleMasteryArenaEngine.SCENARIO_ID ||
            isCyrekodeTownHub
        if (isSafeTownHub) {
            actions.add("👤 キャラクター管理・経験点成長・装備変更を開く" to {
                val firstId = party.firstOrNull()?.id ?: ""
                startActivity(Intent(this, CharacterActivity::class.java).putExtra(CharacterActivity.EXTRA_CHAR_ID, firstId))
            })
            if (activeScenarioId == ViceCityCampaignEngine.SCENARIO_ID) {
                actions.add("🛒 ヴァイスシティ大通りの武装商店群を開く" to {
                    val firstId = party.firstOrNull()?.id ?: ""
                    startActivity(
                        Intent(this, ShopActivity::class.java)
                            .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                            .putExtra(ShopActivity.EXTRA_REGION_ID, "kolgana_vice_city")
                            .putExtra(ShopActivity.EXTRA_FACILITY_ID, "fac_vc_main_street_shops")
                    )
                })
            } else if (activeScenarioId in setOf(ScenarioSaveRepository.SCENARIO_1_ID, ScenarioSaveRepository.SCENARIO_2_ID)) {
                actions.add("🛒 グランゼールの店舗・バザールで買い物をする" to {
                    val firstId = party.firstOrNull()?.id ?: ""
                    startActivity(
                        Intent(this, ShopActivity::class.java)
                            .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                            .putExtra(ShopActivity.EXTRA_REGION_ID, "bullight_granzale")
                            .putExtra(ShopActivity.EXTRA_FACILITY_ID, "fac_granzale_shop")
                    )
                })
            } else if (isCyrekodeTownHub) {
                actions.add("🛒 ライダーギルド＆空遊ギルド購買部（サイレックオード特産7種）を開く" to {
                    val firstId = party.firstOrNull()?.id ?: ""
                    startActivity(
                        Intent(this, ShopActivity::class.java)
                            .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                            .putExtra(ShopActivity.EXTRA_REGION_ID, "ursila_cyrekode")
                            .putExtra(ShopActivity.EXTRA_FACILITY_ID, "fac_cyk_rider_sky_shop")
                    )
                })
            }
        }

        // 同一地域内に複数のイベントが存在する場合（例：グランゼールの〈欠片喰らい〉と『夜の目を追え』）、現在地内のイベント間のみ切替可
        if (freeTalkNpc == null && freeTalkResident == null) {
            val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
            val regionalScenarios = ScenarioSaveRepository.listScenariosForRegion(db, curRegId)
                .filter { it.scenarioId != activeScenarioId }
            for (other in regionalScenarios) {
                actions.add("🎭 現在地内の別イベント『${other.title}』(推奨Lv.${other.recommendedLv})へ移行" to {
                    ScenarioSaveRepository.saveState(this, state)
                    loadAndStartScenario(other.scenarioId)
                })
            }

            actions.add("🔄 この地域シナリオの進行状況を最初からやり直す" to {
                AlertDialog.Builder(this)
                    .setTitle("進行状況のリセット確認")
                    .setMessage("現在プレイ中の地域シナリオの進行を初期化して最初から遊び直しますか？（PCの経験点・所持金・装備は維持されます）")
                    .setPositiveButton("最初から始める") { _, _ ->
                        ScenarioSaveRepository.resetState(this, activeScenarioId)
                        loadAndStartScenario(activeScenarioId)
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
            })
        }

        val statusReport = party.joinToString("\n") { pc ->
            val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val tags = st.statusTags().joinToString(" ").ifBlank { "異常なし" }
            "・${pc.characterName}（Lv.${pc.adventurerLevel()} ${pc.race}）: HP ${st.currentHp}/${st.maxHp} ｜ MP ${st.currentMp}/${st.maxMp} ［$tags］"
        }

        val builder = StyledChoiceDialog.Builder(this)
            .setTitle("🎒 パーティ探索メニュー（所持金計:${ScenarioPartyHelper.totalPartyGold(party)}G）")
        if (actions.isEmpty()) {
            builder.setMessage("$statusReport\n\n現在この場で使用できるポーションや回復MPがありません。")
        } else {
            val labels = actions.map { it.first }.toTypedArray()
            builder.setItems(labels) { _, idx -> actions[idx].second.invoke() }
        }
        builder.setNegativeButton("閉じる", null).show()
    }

    private fun promptTargetPc(title: String, party: List<CharacterSheet>, onPicked: (CharacterSheet) -> Unit) {
        val labels = party.map { pc ->
            val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            "${pc.characterName}（HP ${st.currentHp}/${st.maxHp} ／ MP ${st.currentMp}/${st.maxMp}）${st.statusTags().joinToString(" ")}"
        }.toTypedArray()
        StyledChoiceDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, idx -> onPicked(party[idx]) }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 拡張JSONシナリオ（DataPackImporter連携）ランナー
    // =========================================================================
    private fun ensureCustomScenarioInitialized(scenarioId: String) {
        val def = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == scenarioId } ?: return
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)
        if (state.chatHistory.isNotEmpty()) return
        enterCustomNode(def, def.startNodeId)
    }

    private fun enterCustomNode(def: CustomJsonScenarioDef, nodeId: String) {
        val node = def.nodes[nodeId] ?: return
        state.sceneId = nodeId
        if (node.gmText.isNotBlank()) state.appendGm(node.gmText, "📖 ${def.title}")
        if (node.npcSpeech.isNotBlank()) {
            state.appendNpc(node.npcName.ifBlank { "NPC" }, node.npcTitle, node.npcEmoji, "#38BDF8", node.npcSpeech)
        }
    }

    private fun buildCustomScenarioChoices(def: CustomJsonScenarioDef?): List<ScenarioChoiceOption> {
        if (def == null) return emptyList()
        val node = def.nodes[state.sceneId]
        if (node == null || node.choices.isEmpty()) {
            return listOf(
                ScenarioChoiceOption("custom_return_map", "🗺", "ラクシア世界地図へ戻る", accentStyle = "primary"),
                ScenarioChoiceOption("custom_reset", "🔄", "最初からもう一度プレイする", accentStyle = "sub")
            )
        }
        return node.choices.map { c ->
            val icon = when {
                c.battleMonsterId.isNotBlank() -> "⚔"
                c.checkSkill.isNotBlank() -> "🎲"
                else -> "💬"
            }
            val style = when {
                c.battleMonsterId.isNotBlank() -> "combat"
                c.checkSkill.isNotBlank() -> "check"
                else -> "primary"
            }
            ScenarioChoiceOption(c.id, icon, c.label, c.playerSpeech, accentStyle = style)
        }
    }

    private fun handleCustomScenarioChoice(
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        val def = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == activeScenarioId } ?: return
        if (choice.id == "custom_return_map") {
            navigateToWorldMapRegion(def.regionId)
            return
        }
        if (choice.id == "custom_reset") {
            ScenarioSaveRepository.resetState(this, activeScenarioId)
            loadAndStartScenario(activeScenarioId)
            return
        }
        val node = def.nodes[state.sceneId] ?: return
        val cSpec = node.choices.firstOrNull { it.id == choice.id } ?: return
        if (choice.playerSpeechText.isNotBlank()) state.appendPlayer(choice.playerSpeechText)

        if (cSpec.rewardGoldPerPc > 0 || cSpec.rewardExpPerPc > 0) {
            ScenarioPartyHelper.awardPartyGoldAndExp(this, cSpec.rewardGoldPerPc, cSpec.rewardExpPerPc, 0, "拡張シナリオ『${def.title}』報酬")
            state.appendSystem("💰 各PCへ報酬 +${cSpec.rewardGoldPerPc}G / +${cSpec.rewardExpPerPc}EXP を記帳しました！", "報酬獲得")
        }

        if (cSpec.battleMonsterId.isNotBlank()) {
            state.setFlag("custom_next_${cSpec.id}:${cSpec.nextNodeId}", true)
            onRequestBattle(
                ScenarioBattleSpec(
                    battleId = "custom_${cSpec.id}",
                    title = "【${def.title}】遭遇戦",
                    monsters = listOf(cSpec.battleMonsterId to cSpec.battleCount.coerceAtLeast(1))
                )
            )
            return
        }

        if (cSpec.checkSkill.isNotBlank()) {
            val kind = CheckSkillKind.values().firstOrNull { it.name.equals(cSpec.checkSkill, ignoreCase = true) }
                ?: CheckSkillKind.SEARCH_INDOOR
            val mode = CheckExecutionMode.values().firstOrNull { it.name.equals(cSpec.checkMode, ignoreCase = true) }
                ?: CheckExecutionMode.REPRESENTATIVE
            onRequestCheck(ActionCheckSpec(cSpec.id, cSpec.label, kind, mode, cSpec.checkDc)) { res ->
                state.appendSystem(res.formatChipText(), "行為判定")
                val dest = if (res.overallSuccess) cSpec.nextNodeId else cSpec.failNodeId.ifBlank { cSpec.nextNodeId }
                if (dest.isNotBlank()) enterCustomNode(def, dest)
                onUiUpdated()
            }
            return
        }

        if (cSpec.nextNodeId.isNotBlank()) {
            enterCustomNode(def, cSpec.nextNodeId)
        } else {
            state.isCompleted = true
        }
        onUiUpdated()
    }

    private fun onCustomBattleFinished(battleId: String, victory: Boolean, defeatedLvSum: Int) {
        val def = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == activeScenarioId } ?: return
        val cid = battleId.removePrefix("custom_")
        val nextKey = state.flags.firstOrNull { it.startsWith("custom_next_${cid}:") }
        val nextNode = nextKey?.substringAfter(":", "").orEmpty()
        if (victory && nextNode.isNotBlank()) {
            enterCustomNode(def, nextNode)
        }
    }
}
