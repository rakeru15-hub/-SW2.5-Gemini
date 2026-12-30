package com.example.sw25floating.scenario

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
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
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.RatingCalculator
import com.example.sw25floating.character.CharacterActivity
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.world.RaxiaWorldRepository
import com.example.sw25floating.world.WorldCombatPayload
import org.json.JSONObject
import kotlin.random.Random

/**
 * アプリGM進行・現代的会話画面＋状況別行為判定＋ビジュアルダンジョン探索アクティビティ
 * - 『冒険の国グランゼール』公式シナリオ①『魔剣の迷宮〈欠片喰らい〉の冒険』
 * - 『冒険の国グランゼール』公式シナリオ②『夜の目を追え』
 * - DataPackImporter で追加された拡張JSONシナリオ（今後の地域サプリ対応）
 */
class GmScenarioActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SCENARIO_ID = "extra_scenario_id"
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
    private lateinit var scrollChat: ScrollView
    private lateinit var containerChat: LinearLayout
    private lateinit var tvChoicePrompt: TextView
    private lateinit var scrollChoices: ScrollView
    private lateinit var containerChoices: LinearLayout

    private var activeScenarioId: String = ""
    private var state: ScenarioRuntimeState = ScenarioRuntimeState(ScenarioSaveRepository.SCENARIO_1_ID)
    private var isMapPanelVisible: Boolean = true
    private var isMapPanelExpanded: Boolean = false
    private var currentChoices: List<ScenarioChoiceOption> = emptyList()

    private val scenarioBattleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val pendingId = state.pendingBattleId
            if (pendingId.isBlank()) return@registerForActivityResult
            state.pendingBattleId = ""

            var victory = false
            var defeatedLvSum = 0

            val rawJson = result.data?.getStringExtra(CombatActivity.EXTRA_SCENARIO_RESULT_JSON).orEmpty()
            if (result.resultCode == Activity.RESULT_OK && rawJson.isNotBlank()) {
                try {
                    val obj = JSONObject(rawJson)
                    victory = obj.optBoolean("victory", false)
                    defeatedLvSum = obj.optInt("defeatedLvSum", 0)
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

            dispatchBattleFinished(pendingId, victory, defeatedLvSum)
            ScenarioSaveRepository.saveState(this, state)
            renderAll(scrollToBottom = true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gm_scenario)

        db = Sw25Database.getInstance(this)
        ratingCalculator = RatingCalculator(this)

        bindViews()
        setupControls()

        val requestedId = intent.getStringExtra(EXTRA_SCENARIO_ID).orEmpty()
        if (requestedId.isNotBlank()) {
            loadAndStartScenario(requestedId)
        } else {
            // デフォルトでシナリオ1を読み込みつつ、シナリオ選択ハブを表示
            loadAndStartScenario(ScenarioSaveRepository.SCENARIO_1_ID)
            showScenarioSelectorDialog(cancelable = true)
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
        scrollChat = findViewById(R.id.scroll_chat_timeline)
        containerChat = findViewById(R.id.container_chat_messages)
        tvChoicePrompt = findViewById(R.id.tv_choice_dock_prompt)
        scrollChoices = findViewById(R.id.scroll_player_choices)
        containerChoices = findViewById(R.id.container_player_choices)
    }

    private fun setupControls() {
        findViewById<Button>(R.id.btn_scenario_back).setOnClickListener {
            ScenarioSaveRepository.saveState(this, state)
            finish()
        }
        findViewById<Button>(R.id.btn_scenario_switch).setOnClickListener {
            ScenarioSaveRepository.saveState(this, state)
            showScenarioSelectorDialog(cancelable = true)
        }
        findViewById<Button>(R.id.btn_scenario_party_menu).setOnClickListener {
            showExplorationSupportDialog()
        }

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

    private fun loadAndStartScenario(scenarioId: String) {
        activeScenarioId = scenarioId
        // グランゼールシナリオ開始時は現在地もグランゼールに同期
        if (scenarioId == ScenarioSaveRepository.SCENARIO_1_ID || scenarioId == ScenarioSaveRepository.SCENARIO_2_ID) {
            RaxiaWorldRepository.setPartyRegion(this, "bullight_granzale")
        }
        state = ScenarioSaveRepository.loadState(this, scenarioId)
        when (scenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID -> Scenario1ShardEaterEngine.ensureInitialized(this, state)
            ScenarioSaveRepository.SCENARIO_2_ID -> Scenario2ChaseNightEyeEngine.ensureInitialized(this, state)
            else -> ensureCustomScenarioInitialized(scenarioId)
        }
        isMapPanelVisible = true
        ScenarioSaveRepository.saveState(this, state)
        renderAll(scrollToBottom = true)
    }

    private fun showScenarioSelectorDialog(cancelable: Boolean) {
        val customList = ScenarioSaveRepository.loadCustomScenarios(db)
        data class Entry(val id: String, val label: String)

        fun badge(id: String): String {
            if (!ScenarioSaveRepository.hasSavedProgress(this, id)) return "［新規］"
            val st = ScenarioSaveRepository.loadState(this, id)
            return if (st.isCompleted) "［🏆クリア済］" else "［▶進行中］"
        }

        val entries = mutableListOf(
            Entry(
                ScenarioSaveRepository.SCENARIO_1_ID,
                "${badge(ScenarioSaveRepository.SCENARIO_1_ID)} 公式①『魔剣の迷宮〈欠片喰らい〉の冒険』\n  推奨Lv.2〜3 ｜ 迷宮探索（全18エリア・5大依頼・星の鍵パズル）"
            ),
            Entry(
                ScenarioSaveRepository.SCENARIO_2_ID,
                "${badge(ScenarioSaveRepository.SCENARIO_2_ID)} 公式②『夜の目を追え』\n  推奨Lv.4 ｜ 都市捜査＆枯れた迷宮（時間帯・★警戒値・秘密製造所潜入）"
            )
        )
        for (c in customList) {
            entries.add(
                Entry(
                    c.id,
                    "${badge(c.id)} 拡張『${c.title}』（推奨Lv.${c.recommendedLv}）\n  ${c.summary.ifBlank { "地域拡張パック追加シナリオ" }}"
                )
            )
        }

        AlertDialog.Builder(this)
            .setTitle("🎭 プレイするシナリオを選択（自動セーブ対応）")
            .setItems(entries.map { it.label }.toTypedArray()) { _, which ->
                loadAndStartScenario(entries[which].id)
            }
            .setNeutralButton("🔄 現在のシナリオを最初からやり直す") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("進行状況のリセット確認")
                    .setMessage("現在開いているシナリオの進行状況を初期化して最初から遊び直しますか？（獲得済みのPC経験点や所持品は維持されます）")
                    .setPositiveButton("最初から始める") { _, _ ->
                        ScenarioSaveRepository.resetState(this, activeScenarioId)
                        loadAndStartScenario(activeScenarioId)
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
            }
            .apply {
                if (cancelable) setNegativeButton("閉じる", null)
                setCancelable(cancelable)
            }
            .show()
    }

    // =========================================================================
    // 画面全体レンダリング（ヘッダー・パーティHUD・ダンジョンマップ・現代チャット・選択肢ドック）
    // =========================================================================
    private fun renderAll(scrollToBottom: Boolean) {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)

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
            else -> {
                val custom = ScenarioSaveRepository.loadCustomScenarios(db).firstOrNull { it.id == activeScenarioId }
                tvHeaderTitle.text = "🎭 ${custom?.title ?: "拡張シナリオ"}"
                tvHeaderSub.text = "推奨Lv.${custom?.recommendedLv ?: "1〜5"} ｜ 地域拡張シナリオ"
                currentChoices = buildCustomScenarioChoices(custom)
            }
        }

        renderPartyHudBar(party)
        renderDungeonMapSection()
        renderChatTimeline()
        renderChoiceDock()

        if (scrollToBottom) {
            scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun renderPartyHudBar(party: List<CharacterSheet>) {
        containerPartyHud.removeAllViews()
        for (pc in party) {
            val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val tags = st.statusTags()
            val tagSuffix = if (tags.isEmpty()) "" else " " + tags.joinToString("")
            val lowHp = st.currentHp <= st.maxHp / 3

            val chip = TextView(this).apply {
                text = "${pc.characterName}(Lv${pc.adventurerLevel()}) HP:${st.currentHp}/${st.maxHp} MP:${st.currentMp}/${st.maxMp}$tagSuffix"
                textSize = 10.5f
                setTextColor(if (lowHp) Color.parseColor("#FCA5A5") else Color.parseColor("#E2E8F0"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.parseColor(if (lowHp) "#451A1A" else "#1E293B"))
                    setStroke(dp(1), Color.parseColor(if (tags.isNotEmpty()) "#F59E0B" else "#334155"))
                }
                setPadding(dp(8), dp(4), dp(8), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            }
            containerPartyHud.addView(chip)
        }
    }

    private fun renderDungeonMapSection() {
        if (!state.inDungeonMapMode) {
            btnToggleMap.visibility = View.GONE
            frameMapPanel.visibility = View.GONE
            return
        }
        btnToggleMap.visibility = View.VISIBLE
        btnToggleMap.text = if (isMapPanelVisible) "🗺 マップ隠す" else "🗺 マップ表示"
        frameMapPanel.visibility = if (isMapPanelVisible) View.VISIBLE else View.GONE

        val party = ScenarioPartyHelper.loadActiveParty(this)
        val floor = when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID -> Scenario1ShardEaterEngine.FLOOR_SPEC
            ScenarioSaveRepository.SCENARIO_2_ID -> Scenario2ChaseNightEyeEngine.DRIED_LABYRINTH_SPEC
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
            else -> false
        }
        dungeonMapView.invalidate()
    }

    private fun renderChatTimeline() {
        containerChat.removeAllViews()
        for (entry in state.chatHistory) {
            val view = when (entry.role) {
                ChatSpeakerRole.GM_NARRATION -> buildGmNarrationCard(entry)
                ChatSpeakerRole.NPC_LEFT -> buildNpcSpeechBubble(entry)
                ChatSpeakerRole.PLAYER_RIGHT -> buildPlayerSpeechBubble(entry)
                ChatSpeakerRole.SYSTEM_CHIP -> buildSystemChipView(entry)
            }
            containerChat.addView(view)
        }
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

        val ringCol = try { Color.parseColor(entry.avatarColorHex) } catch (_: Exception) { Color.parseColor("#38BDF8") }
        val avatar = TextView(this).apply {
            text = entry.avatarEmoji.ifBlank { "🗣" }
            textSize = 18f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(2), ringCol)
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                marginEnd = dp(8)
                topMargin = dp(2)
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
            txt.contains("💥") || txt.contains("❌") || txt.contains("☠") || txt.contains("⚠") ->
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

    private fun renderChoiceDock() {
        containerChoices.removeAllViews()
        tvChoicePrompt.text = "💬 選択肢をタップして進行（${currentChoices.size}件）"

        // 選択肢が多い場合も会話欄を圧迫しないようドック高さを自動調整
        val scrollLp = scrollChoices.layoutParams
        scrollLp.height = if (currentChoices.size >= 4) dp(185) else ViewGroup.LayoutParams.WRAP_CONTENT
        scrollChoices.layoutParams = scrollLp

        for (opt in currentChoices) {
            val (bgHex, strokeHex) = when (opt.accentStyle) {
                "combat" -> "#7F1D1D" to "#EF4444"
                "check" -> "#1E3A5F" to "#38BDF8"
                "move" -> "#1E293B" to "#64748B"
                "warn" -> "#451A03" to "#F59E0B"
                "sub" -> "#172033" to "#475569"
                else -> "#0C4A6E" to "#38BDF8"
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor(bgHex))
                    setStroke(dp(1), Color.parseColor(strokeHex))
                }
                setPadding(dp(11), dp(7), dp(11), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(5) }
                setOnClickListener {
                    onPlayerChoiceSelected(opt)
                }
            }

            card.addView(TextView(this).apply {
                text = "${opt.categoryIcon} ${opt.label}"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            if (opt.subHint.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = opt.subHint
                    textSize = 10f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(dp(16), dp(1), 0, 0)
                })
            }
            containerChoices.addView(card)
        }
    }

    private fun onPlayerChoiceSelected(choice: ScenarioChoiceOption) {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        val requestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit = { spec, cb ->
            ActionCheckResolver.promptAndExecuteCheck(this, spec, party, state) { res ->
                cb(res)
                ScenarioSaveRepository.saveState(this, state)
                renderAll(scrollToBottom = true)
            }
        }
        val requestBattle: (ScenarioBattleSpec) -> Unit = { battleSpec ->
            launchScenarioBattle(battleSpec)
        }
        val onUpdated = {
            ScenarioSaveRepository.saveState(this, state)
            renderAll(scrollToBottom = true)
        }

        when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID ->
                Scenario1ShardEaterEngine.handleChoice(this, state, choice, requestCheck, requestBattle, onUpdated)
            ScenarioSaveRepository.SCENARIO_2_ID ->
                Scenario2ChaseNightEyeEngine.handleChoice(this, state, choice, requestCheck, requestBattle, onUpdated)
            else ->
                handleCustomScenarioChoice(choice, requestCheck, requestBattle, onUpdated)
        }
    }

    private fun handleMapRoomTap(tapped: DungeonRoomNode) {
        if (tapped.id == state.currentRoomId) {
            Toast.makeText(this, "現在地: [${tapped.code}] ${tapped.name}", Toast.LENGTH_SHORT).show()
            return
        }
        // 現在の選択肢の中に該当部屋への移動または扉操作があればそのまま実行
        val match = currentChoices.firstOrNull { opt ->
            opt.id == "move_${tapped.id}" ||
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
            Toast.makeText(this, "[${tapped.code}] ${tapped.name}（隣接する部屋から順番に進めます）", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchScenarioBattle(spec: ScenarioBattleSpec) {
        state.pendingBattleId = spec.battleId
        ScenarioSaveRepository.saveState(this, state)

        val payload = WorldCombatPayload(
            sourceKind = "scenario_battle",
            referenceId = spec.battleId,
            title = spec.title,
            regionId = "bullight_granzale",
            monsterIds = spec.monsters,
            swordShardsOnLeader = spec.leaderSwordShards
        )
        val intent = Intent(this, CombatActivity::class.java)
            .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
            .putExtra(CombatActivity.EXTRA_SCENARIO_BATTLE_JSON, spec.toJsonString(state.pcStatuses))
        scenarioBattleLauncher.launch(intent)
    }

    private fun dispatchBattleFinished(battleId: String, victory: Boolean, defeatedLvSum: Int) {
        when (activeScenarioId) {
            ScenarioSaveRepository.SCENARIO_1_ID ->
                Scenario1ShardEaterEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            ScenarioSaveRepository.SCENARIO_2_ID ->
                Scenario2ChaseNightEyeEngine.onBattleFinished(this, state, battleId, victory, defeatedLvSum)
            else ->
                onCustomBattleFinished(battleId, victory, defeatedLvSum)
        }
    }

    // =========================================================================
    // 🎒 探索サポートメニュー（回復ポーション・治癒魔法・薬用キノコ・迷宮の案内人呼出・地上準備）
    // =========================================================================
    private fun showExplorationSupportDialog() {
        val party = ScenarioPartyHelper.loadActiveParty(this)
        state.syncPartySheets(party)

        val potions = ScenarioPartyHelper.countItem(party, "itm_healing_potion", "ヒーリングポーション")
        val herbs = ScenarioPartyHelper.countItem(party, "itm_lifesaving_grass", "救命草")
        val manaHerbs = ScenarioPartyHelper.countItem(party, "itm_magic_herb", "魔香草")
        val mushrooms = ScenarioPartyHelper.countItem(party, "grz_medicinal_mushroom", "薬用キノコ")
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")

        val actions = mutableListOf<Pair<String, () -> Unit>>()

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
                        ScenarioSaveRepository.saveState(this, state)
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
                        ScenarioSaveRepository.saveState(this, state)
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
                        ScenarioSaveRepository.saveState(this, state)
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
                    ScenarioSaveRepository.saveState(this, state)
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
                    ScenarioSaveRepository.saveState(this, state)
                    renderAll(false)
                }
            })
        }

        // シナリオ1で『迷宮の案内人』に出会っている場合、迷宮内どこでも呼出可能（Book p.56準拠！）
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

        // 地上にいる間はキャラクター成長画面・グランゼール地域ショップへ直接アクセス可能
        if (!state.inDungeonMapMode) {
            actions.add("👤 キャラクター管理・経験点成長を開く（地上拠点）" to {
                val firstId = party.firstOrNull()?.id ?: ""
                startActivity(Intent(this, CharacterActivity::class.java).putExtra(CharacterActivity.EXTRA_CHAR_ID, firstId))
            })
            actions.add("🛒 グランゼールの店舗・バザールで買い物をする（地上拠点）" to {
                val firstId = party.firstOrNull()?.id ?: ""
                startActivity(
                    Intent(this, ShopActivity::class.java)
                        .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                        .putExtra(ShopActivity.EXTRA_REGION_ID, "bullight_granzale")
                        .putExtra(ShopActivity.EXTRA_FACILITY_ID, "fac_granzale_shop")
                )
            })
        }

        val statusReport = party.joinToString("\n") { pc ->
            val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val tags = st.statusTags().joinToString(" ").ifBlank { "異常なし" }
            "・${pc.characterName}（Lv.${pc.adventurerLevel()} ${pc.race}）: HP ${st.currentHp}/${st.maxHp} ｜ MP ${st.currentMp}/${st.maxMp} ［$tags］"
        }

        val builder = AlertDialog.Builder(this)
            .setTitle("🎒 パーティ探索メニュー（所持金計:${ScenarioPartyHelper.totalPartyGold(party)}G）")
        if (actions.isEmpty()) {
            builder.setMessage("$statusReport\n\n現在この場で使用できるポーションや回復MPがありません（地上拠点にいる間はショップ購入や宿休養が可能です）。")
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
        AlertDialog.Builder(this)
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
            return listOf(ScenarioChoiceOption("custom_reset", "🔄", "最初からもう一度プレイする", accentStyle = "sub"))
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
