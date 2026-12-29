package com.example.sw25floating.calc

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.sw25floating.MainActivity
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.data.Sw25Database
import kotlin.math.abs

class FloatingCalcService : Service() {

    companion object {
        const val CHANNEL_ID = "sw25_floating_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.example.sw25floating.ACTION_STOP"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var calculator: RatingCalculator

    private lateinit var expandedContainer: LinearLayout
    private lateinit var minimizedBubble: TextView
    private lateinit var dragHandle: View
    private lateinit var tvTitle: TextView
    private lateinit var btnSwitchChar: TextView
    private lateinit var etRating: EditText
    private lateinit var etCrit: EditText
    private lateinit var etDb: EditText
    private lateinit var tvResult: TextView
    private lateinit var tvDetail: TextView
    private lateinit var presetChips: List<TextView>

    private val presetSyncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (::floatingView.isInitialized) {
                refreshPresetChips(applyActiveSlotValues = true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        calculator = RatingCalculator(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        createNotificationChannel()
        startForegroundCompat()
        setupFloatingWindow()

        ContextCompat.registerReceiver(
            this,
            presetSyncReceiver,
            IntentFilter(PresetRepository.ACTION_PRESETS_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        refreshPresetChips(applyActiveSlotValues = true)
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(presetSyncReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
        if (::floatingView.isInitialized && floatingView.isAttachedToWindow) {
            windowManager.removeView(floatingView)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SW2.5 フローティング威力計算",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FloatingCalcService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("SW2.5 威力計算フロート稼働中")
            .setContentText("タップしてアプリを開く")
            .setContentIntent(openIntent)
            .addAction(0, "終了", stopIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun setupFloatingWindow() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.layout_floating_calc, null)
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 180
        }

        expandedContainer = floatingView.findViewById(R.id.expanded_container)
        minimizedBubble = floatingView.findViewById(R.id.minimized_bubble)
        dragHandle = floatingView.findViewById(R.id.drag_handle)
        tvTitle = floatingView.findViewById(R.id.float_tv_title)
        btnSwitchChar = floatingView.findViewById(R.id.float_btn_switch_char)
        etRating = floatingView.findViewById(R.id.float_et_rating)
        etCrit = floatingView.findViewById(R.id.float_et_crit)
        etDb = floatingView.findViewById(R.id.float_et_db)
        tvResult = floatingView.findViewById(R.id.float_tv_result)
        tvDetail = floatingView.findViewById(R.id.float_tv_detail)
        presetChips = listOf(
            floatingView.findViewById(R.id.float_preset_0),
            floatingView.findViewById(R.id.float_preset_1),
            floatingView.findViewById(R.id.float_preset_2),
            floatingView.findViewById(R.id.float_preset_3),
            floatingView.findViewById(R.id.float_preset_4),
            floatingView.findViewById(R.id.float_preset_5)
        )

        val db = Sw25Database.getInstance(this)
        etRating.setText(db.getKv(PresetRepository.KEY_LAST_K, "20"))
        etCrit.setText(db.getKv(PresetRepository.KEY_LAST_C, "10"))
        etDb.setText(db.getKv(PresetRepository.KEY_LAST_DB, "0"))

        btnSwitchChar.setOnClickListener {
            val chars = CharacterRepository.loadAll(this)
            if (chars.size >= 2) {
                val curId = PresetRepository.getLinkedCharacterId(this)
                val curIdx = chars.indexOfFirst { it.id == curId }
                val next = chars[(curIdx + 1) % chars.size]
                PresetRepository.switchLinkedCharacter(this, next.id)
                refreshPresetChips(applyActiveSlotValues = true)
            } else if (chars.size == 1) {
                PresetRepository.syncAllSlotsFromCharacter(this, chars.first(), notify = false)
                refreshPresetChips(applyActiveSlotValues = true)
            }
        }

        refreshPresetChips(applyActiveSlotValues = true)

        floatingView.findViewById<TextView>(R.id.btn_minimize).setOnClickListener {
            expandedContainer.visibility = View.GONE
            minimizedBubble.visibility = View.VISIBLE
            layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            windowManager.updateViewLayout(floatingView, layoutParams)
        }

        floatingView.findViewById<TextView>(R.id.btn_close).setOnClickListener {
            stopSelf()
        }

        floatingView.findViewById<Button>(R.id.float_btn_calc).setOnClickListener {
            calculateAndShow()
        }

        attachDragListener(dragHandle, onClick = null)
        attachDragListener(minimizedBubble) {
            minimizedBubble.visibility = View.GONE
            expandedContainer.visibility = View.VISIBLE
            layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            windowManager.updateViewLayout(floatingView, layoutParams)
            refreshPresetChips(applyActiveSlotValues = false)
        }

        windowManager.addView(floatingView, layoutParams)
    }

    private fun refreshPresetChips(applyActiveSlotValues: Boolean) {
        val presets = PresetRepository.ensureCharacterLinked(this)
        val activeSlot = PresetRepository.getActiveSlot(this)
        val chars = CharacterRepository.loadAll(this)
        val linkedChar = PresetRepository.getLinkedCharacter(this)

        tvTitle.text = if (linkedChar != null) {
            "⠿ ${linkedChar.characterName} (Lv.${linkedChar.adventurerLevel()})"
        } else {
            "⠿ SW2.5 威力"
        }
        btnSwitchChar.visibility = if (chars.isNotEmpty()) View.VISIBLE else View.GONE
        btnSwitchChar.text = if (chars.size >= 2) "PC切替" else "同期"

        val colorPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colorBlue = ContextCompat.getColor(this, R.color.accent_blue)

        presets.forEachIndexed { idx, p ->
            val chip = presetChips[idx]
            chip.text = p.displayTitle()
            val isSelected = idx == activeSlot && !p.isEmpty
            chip.alpha = when {
                isSelected -> 1.0f
                !p.isEmpty -> 0.85f
                else -> 0.45f
            }
            chip.setTextColor(if (isSelected) colorBlue else colorPrimary)
            chip.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)

            chip.setOnClickListener {
                if (!p.isEmpty) {
                    PresetRepository.setActiveSlot(this, idx)
                    etRating.setText(p.effectiveK().toString())
                    etCrit.setText(p.effectiveCritical().toString())
                    etDb.setText(p.effectiveDb().toString())
                    refreshPresetChips(applyActiveSlotValues = false)
                    calculateAndShow()
                }
            }
        }

        if (applyActiveSlotValues) {
            val active = presets.getOrNull(activeSlot)
            if (active != null && !active.isEmpty) {
                etRating.setText(active.effectiveK().toString())
                etCrit.setText(active.effectiveCritical().toString())
                etDb.setText(active.effectiveDb().toString())
            }
        }
    }

    private fun calculateAndShow() {
        val k = etRating.text.toString().toIntOrNull()
        val c = etCrit.text.toString().toIntOrNull()
        val dbVal = etDb.text.toString().toIntOrNull()
        if (k == null || c == null || dbVal == null) {
            tvResult.text = "数値を入力してください"
            tvDetail.text = ""
            return
        }
        try {
            val sw25Db = Sw25Database.getInstance(this)
            sw25Db.setKv(PresetRepository.KEY_LAST_K, k.toString())
            sw25Db.setKv(PresetRepository.KEY_LAST_C, c.toString())
            sw25Db.setKv(PresetRepository.KEY_LAST_DB, dbVal.toString())
            val res = calculator.calculate(k, c, dbVal)
            tvResult.text = res.formatOutput()

            val activePreset = PresetRepository.loadAll(this).getOrNull(PresetRepository.getActiveSlot(this))
            val hitPrefix = if (activePreset != null &&
                activePreset.isCharacterLinked() &&
                activePreset.effectiveK() == k &&
                activePreset.effectiveCritical() == c &&
                activePreset.effectiveDb() == dbVal
            ) {
                "[${activePreset.displayTitle()} ${activePreset.hitLabel()}+${activePreset.effectiveHit()}] "
            } else {
                ""
            }
            tvDetail.text = "$hitPrefix${res.formatDetailLine()}"
        } catch (e: IllegalArgumentException) {
            tvResult.text = e.message ?: "入力エラー"
            tvDetail.text = ""
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(target: View, onClick: (() -> Unit)?) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = false

        target.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) isClick = false
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    windowManager.updateViewLayout(floatingView, layoutParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) onClick?.invoke()
                    true
                }
                else -> false
            }
        }
    }
}
