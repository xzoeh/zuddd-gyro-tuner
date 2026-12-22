package com.zuddd.gyrotuner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var repo: ProfileRepository
    private lateinit var tvPermissionStatus: TextView
    private lateinit var spinnerProfiles: Spinner
    private lateinit var etNewDevice: EditText
    private lateinit var tvSummaryMain: TextView

    private var deviceNames: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repo = ProfileRepository(this)
        tvPermissionStatus = findViewById(R.id.tvPermissionStatus)
        spinnerProfiles = findViewById(R.id.spinnerProfiles)
        etNewDevice = findViewById(R.id.etNewDevice)
        tvSummaryMain = findViewById(R.id.tvSummaryMain)

        findViewById<Button>(R.id.btnGrantOverlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnAddProfile).setOnClickListener {
            val name = etNewDevice.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(this, "Masukkan nama device dulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val current = repo.getProfiles().firstOrNull { it.deviceName == repo.getActiveDevice() }
                ?: TunerProfile(deviceName = name)
            repo.saveProfile(current.copy(deviceName = name))
            repo.setActiveDevice(name)
            etNewDevice.text.clear()
            refreshProfilesAndSummary()
            Toast.makeText(this, "Profil $name tersimpan", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStartOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Aktifkan izin overlay dulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        }

        findViewById<Button>(R.id.btnStopOverlay).setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
        }

        findViewById<Button>(R.id.btnCopySummaryMain).setOnClickListener {
            val active = repo.getActiveDevice()
            val profile = repo.getProfiles().firstOrNull { it.deviceName == active }
                ?: TunerProfile(deviceName = active)
            val summary = repo.buildSummaryText(profile)
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Zuddd Gyro Tuner", summary))
            Toast.makeText(this, "Rangkuman disalin", Toast.LENGTH_SHORT).show()
        }

        refreshProfilesAndSummary()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionUi()
        refreshProfilesAndSummary()
    }

    private fun updatePermissionUi() {
        val allowed = Settings.canDrawOverlays(this)
        tvPermissionStatus.text = if (allowed) {
            "Status izin overlay: DIIZINKAN (siap di atas PUBG)"
        } else {
            "Status izin overlay: BELUM DIIZINKAN"
        }
    }

    private fun refreshProfilesAndSummary() {
        val profiles = repo.getProfiles()
        deviceNames = profiles.map { it.deviceName }
        val active = repo.getActiveDevice()

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, deviceNames)
        spinnerProfiles.adapter = adapter
        val idx = deviceNames.indexOfFirst { it == active }.coerceAtLeast(0)
        spinnerProfiles.setSelection(idx, false)

        spinnerProfiles.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val chosen = deviceNames[pos]
                repo.setActiveDevice(chosen)
                renderSummary(chosen)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        renderSummary(active)
    }

    private fun renderSummary(deviceName: String) {
        val profile = repo.getProfiles().firstOrNull { it.deviceName == deviceName }
            ?: TunerProfile(deviceName = deviceName)
        tvSummaryMain.text = repo.buildSummaryText(profile)
    }
}
