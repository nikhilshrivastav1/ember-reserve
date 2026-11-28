package com.ember.reserve

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private lateinit var batteryText: TextView
    private lateinit var statusText: TextView
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (scale > 0) level * 100 / scale else -1
            batteryText.text = "🔋 $pct%"
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("ember", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 72, 48, 48)
            setBackgroundColor(Color.parseColor("#12100C"))
        }
        fun label(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.parseColor("#F6EEE1")); textSize = 15f
            setPadding(0, 18, 0, 6)
        }
        root.addView(TextView(this).apply {
            text = "EMBER RESERVE"; setTextColor(Color.parseColor("#FFB347"))
            textSize = 26f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(label("The last 15%, kept in the dark."))
        batteryText = TextView(this).apply {
            textSize = 54f; setTextColor(Color.parseColor("#FF7A1A")); setPadding(0, 24, 0, 8)
        }
        root.addView(batteryText)

        val thrLabel = label("Reserve threshold: ${prefs.getInt("threshold", 15)}%")
        root.addView(thrLabel)
        val seek = SeekBar(this).apply { max = 25; progress = prefs.getInt("threshold", 15) - 5 }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                val v = p + 5
                thrLabel.text = "Reserve threshold: $v%"
                prefs.edit().putInt("threshold", v).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(seek)

        root.addView(label("Seal PIN (4 digits)"))
        val pin = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getString("pin", "1122"))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#272017"))
            setPadding(24, 24, 24, 24)
        }
        pin.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                val v = s?.toString() ?: ""
                if (v.length == 4 && v.all { it.isDigit() }) prefs.edit().putString("pin", v).apply()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        root.addView(pin)

        statusText = label("")
        statusText.setTextColor(Color.parseColor("#CBBAA6"))
        root.addView(statusText)

        val overlayBtn = Button(this).apply { text = "1 · Grant overlay permission" }
        overlayBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        root.addView(overlayBtn)

        val armBtn = Button(this).apply { text = "2 · Arm the reserve guard" }
        armBtn.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) { toast("Grant overlay permission first ☝️"); return@setOnClickListener }
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
            }
            startForegroundService(Intent(this, GuardService::class.java))
            toast("Guard armed 🔥")
        }
        root.addView(armBtn)

        val testBtn = Button(this).apply { text = "3 · Test the seal right now" }
        testBtn.setOnClickListener { startActivity(Intent(this, ReserveActivity::class.java)) }
        root.addView(testBtn)

        val disarmBtn = Button(this).apply { text = "Disarm guard" }
        disarmBtn.setOnClickListener {
            stopService(Intent(this, GuardService::class.java)); toast("Guard disarmed")
        }
        root.addView(disarmBtn)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    override fun onResume() {
        super.onResume()
        val f = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, f)
        statusText.text = if (Settings.canDrawOverlays(this)) "Overlay ✓ — ready to arm." else "Overlay permission missing."
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
    }
}