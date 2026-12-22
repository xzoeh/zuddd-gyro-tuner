package com.zuddd.gyrotuner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var repo: ProfileRepository
    private var rootView: View? = null
    private var params: WindowManager.LayoutParams? = null

    private var activeSection = "gyro" // "ads", "gyro", "adsGyro"
    private var activeDevice: String = ProfileRepository.DEFAULT_DEVICE

    private val scopeDefs = listOf(
        "tppNoScope" to "TPP No Scope",
        "redDot" to "Red Dot",
        "scope2x" to "2x Scope",
        "scope3x" to "3x Scope",
        "scope4x" to "4x Scope",
        "scope6x" to "6x Scope",
        "scope8x" to "8x Scope"
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        repo = ProfileRepository(this)
        activeDevice = repo.getActiveDevice()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        startForeground(101, buildNotification())
        attachOverlay()
    }

    private fun buildNotification(): Notification {
        val channelId = "zuddd_gyro_tuner_fgs"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Zuddd Gyro Tuner Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Zuddd Gyro Tuner Aktif")
            .setContentText("Fine-tuning ±1% siap di atas PUBG")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
    }

    private fun attachOverlay() {
        if (rootView != null) return

        val view = LayoutInflater.from(this).inflate(R.layout.layout_floating_panel, null)
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 48
            y = 96
        }

        val bubble = view.findViewById<TextView>(R.id.tvBubble)
        val panel = view.findViewById<LinearLayout>(R.id.panelRoot)
        val dragHandle = view.findViewById<TextView>(R.id.tvDragHandle)
        val btnMinimize = view.findViewById<Button>(R.id.btnMinimize)
        val btnStop = view.findViewById<Button>(R.id.btnStopOverlay)
        val btnCopy = view.findViewById<Button>(R.id.btnCopySummary)
        val spinnerDevice = view.findViewById<Spinner>(R.id.spinnerDevice)

        setupDrag(dragHandle, layoutParams)
        setupDrag(bubble, layoutParams)

        btnMinimize.setOnClickListener {
            panel.visibility = View.GONE
            bubble.visibility = View.VISIBLE
        }
        bubble.setOnClickListener {
            bubble.visibility = View.GONE
            panel.visibility = View.VISIBLE
            refreshUi(view)
        }
        btnStop.setOnClickListener {
            stopSelf()
        }

        view.findViewById<Button>(R.id.btnTabAds).setOnClickListener {
            activeSection = "ads"
            refreshUi(view)
        }
        view.findViewById<Button>(R.id.btnTabGyro).setOnClickListener {
            activeSection = "gyro"
            refreshUi(view)
        }
        view.findViewById<Button>(R.id.btnTabAdsGyro).setOnClickListener {
            activeSection = "adsGyro"
            refreshUi(view)
        }

        btnCopy.setOnClickListener {
            val profile = getCurrentProfile()
            val summary = repo.buildSummaryText(profile)
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Zuddd Gyro Tuner", summary))
            Toast.makeText(this, "Rangkuman ${profile.deviceName} disalin", Toast.LENGTH_SHORT).show()
        }

        val profiles = repo.getProfiles()
        val deviceNames = profiles.map { it.deviceName }
        spinnerDevice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, deviceNames)
        val initialIdx = deviceNames.indexOfFirst { it == activeDevice }.coerceAtLeast(0)
        spinnerDevice.setSelection(initialIdx, false)
        spinnerDevice.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                activeDevice = deviceNames[pos]
                repo.setActiveDevice(activeDevice)
                refreshUi(view)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        rootView = view
        params = layoutParams
        windowManager.addView(view, layoutParams)
        refreshUi(view)
    }

    private fun setupDrag(handle: View, lp: WindowManager.LayoutParams) {
        var initialX = 0
        var initialY = 0
        var startTouchX = 0f
        var startTouchY = 0f
        var moved = false

        handle.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    startTouchX = event.rawX
                    startTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startTouchX).toInt()
                    val dy = (event.rawY - startTouchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    val bounds = windowManager.currentWindowMetrics.bounds
                    lp.x = (initialX + dx).coerceIn(0, (bounds.width() - 120).coerceAtLeast(0))
                    lp.y = (initialY + dy).coerceIn(0, (bounds.height() - 120).coerceAtLeast(0))
                    rootView?.let { windowManager.updateViewLayout(it, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && v.id == R.id.tvBubble) v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun getCurrentProfile(): TunerProfile =
        repo.getProfiles().firstOrNull { it.deviceName == activeDevice }
            ?: TunerProfile(deviceName = activeDevice)

    private fun refreshUi(root: View) {
        val profile = getCurrentProfile()
        val set = when (activeSection) {
            "ads" -> profile.ads
            "gyro" -> profile.gyro
            else -> profile.adsGyro
        }

        val btnAds = root.findViewById<Button>(R.id.btnTabAds)
        val btnGyro = root.findViewById<Button>(R.id.btnTabGyro)
        val btnAdsGyro = root.findViewById<Button>(R.id.btnTabAdsGyro)
        btnAds.setTextColor(if (activeSection == "ads") Color.CYAN else Color.WHITE)
        btnGyro.setTextColor(if (activeSection == "gyro") Color.CYAN else Color.WHITE)
        btnAdsGyro.setTextColor(if (activeSection == "adsGyro") Color.CYAN else Color.WHITE)

        val container = root.findViewById<LinearLayout>(R.id.containerScopes)
        container.removeAllViews()

        val values = mapOf(
            "tppNoScope" to set.tppNoScope,
            "redDot" to set.redDot,
            "scope2x" to set.scope2x,
            "scope3x" to set.scope3x,
            "scope4x" to set.scope4x,
            "scope6x" to set.scope6x,
            "scope8x" to set.scope8x
        )

        scopeDefs.forEach { (key, label) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 3, 0, 3)
            }
            val tvName = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 11f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnMinus = Button(this).apply {
                text = "-1"
                textSize = 10f
                minWidth = 0
                minimumWidth = 0
                setPadding(16, 4, 16, 4)
                setOnClickListener {
                    repo.adjustValue(activeDevice, activeSection, key, -ProfileRepository.STEP_PERCENT)
                    refreshUi(root)
                }
            }
            val tvVal = TextView(this).apply {
                text = "${values[key] ?: 0}%"
                setTextColor(Color.parseColor("#00E5FF"))
                textSize = 12f
                gravity = Gravity.CENTER
                minWidth = 90
            }
            val btnPlus = Button(this).apply {
                text = "+1"
                textSize = 10f
                minWidth = 0
                minimumWidth = 0
                setPadding(16, 4, 16, 4)
                setOnClickListener {
                    repo.adjustValue(activeDevice, activeSection, key, ProfileRepository.STEP_PERCENT)
                    refreshUi(root)
                }
            }
            row.addView(tvName)
            row.addView(btnMinus)
            row.addView(tvVal)
            row.addView(btnPlus)
            container.addView(row)
        }

        val summary = repo.buildSummaryText(profile)
        root.findViewById<TextView>(R.id.tvSummaryPreview).text = summary
    }

    override fun onDestroy() {
        rootView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        rootView = null
        super.onDestroy()
    }
}
