package com.ember.reserve

import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

class ReserveActivity : Activity() {
    private var taps = 0
    private var lastTap = 0L
    private var torchOn = false
    private var sosOn = false
    private var sosIdx = 0
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var fake: LinearLayout
    private lateinit var pinView: LinearLayout
    private lateinit var survival: LinearLayout
    private lateinit var pinInput: EditText
    private var tone: ToneGenerator? = null
    private val sosPattern = listOf(140 to 140, 140 to 140, 140 to 140,
        420 to 140, 420 to 140, 420 to 140, 140 to 140, 140 to 140, 140 to 900)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        buildFake(); buildPin(); buildSurvival()
        root.addView(fake); root.addView(pinView); root.addView(survival)
        setContentView(root)
        show("fake")
    }

    private fun show(which: String) {
        fake.visibility = if (which == "fake") View.VISIBLE else View.GONE
        pinView.visibility = if (which == "pin") View.VISIBLE else View.GONE
        survival.visibility = if (which == "survival") View.VISIBLE else View.GONE
        if (which != "survival") { stopSos(); setTorch(false) }
    }

    private fun centered() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(64, 64, 64, 64)
    }

    private fun buildFake() {
        fake = centered()
        fake.addView(TextView(this).apply {
            text = "1%"; textSize = 96f; setTextColor(Color.parseColor("#FF4D3D"))
            gravity = Gravity.CENTER
        })
        fake.addView(TextView(this).apply {
            text = "Battery critically low"; textSize = 16f
            setTextColor(Color.parseColor("#FF8A7A")); gravity = Gravity.CENTER
        })
        fake.addView(TextView(this).apply {
            text = "shutting down soon…"; textSize = 12f
            setTextColor(Color.parseColor("#7A4A42")); gravity = Gravity.CENTER; setPadding(0, 12, 0, 60)
        })
        val ember = Button(this).apply { text = "🔥"; textSize = 22f }
        ember.setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - lastTap > 3500) taps = 0
            lastTap = now; taps++
            if (taps >= 5) { taps = 0; show("pin") }
        }
        fake.addView(ember)
    }

    private fun buildPin() {
        pinView = centered()
        pinView.addView(TextView(this).apply {
            text = "BREAK THE SEAL"; textSize = 18f
            setTextColor(Color.parseColor("#FFB347")); gravity = Gravity.CENTER
        })
        pinInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "4-digit PIN"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            textSize = 24f; gravity = Gravity.CENTER
        }
        pinView.addView(pinInput)
        val unseal = Button(this).apply { text = "🔓 Unseal reserve" }
        unseal.setOnClickListener {
            val pin = getSharedPreferences("ember", MODE_PRIVATE).getString("pin", "1122")
            if (pinInput.text.toString() == pin) {
                pinInput.setText(""); show("survival")
                Toast.makeText(this, "Reserve live 💚", Toast.LENGTH_SHORT).show()
            } else {
                pinInput.setText("")
                Toast.makeText(this, "Wrong PIN — seal holds.", Toast.LENGTH_SHORT).show()
            }
        }
        pinView.addView(unseal)
        val stay = Button(this).apply { text = "Never mind, stay sealed" }
        stay.setOnClickListener { show("fake") }
        pinView.addView(stay)
    }

    private fun buildSurvival() {
        survival = centered()
        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (scale > 0) level * 100 / scale else 0
        survival.addView(TextView(this).apply {
            text = "RESERVE LIVE · $pct%"; textSize = 22f
            setTextColor(Color.parseColor("#8CFF5A")); gravity = Gravity.CENTER; setPadding(0, 0, 0, 24)
        })
        val torchBtn = Button(this).apply { text = "🔦 Toggle LED torch" }
        torchBtn.setOnClickListener { setTorch(!torchOn) }
        survival.addView(torchBtn)
        val sosBtn = Button(this).apply { text = "🆘 Toggle SOS flasher" }
        sosBtn.setOnClickListener { if (sosOn) stopSos() else startSos() }
        survival.addView(sosBtn)
        val callBtn = Button(this).apply { text = "📞 Open dialer" }
        callBtn.setOnClickListener { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))) }
        survival.addView(callBtn)
        val smsBtn = Button(this).apply { text = "💬 Send emergency SMS" }
        smsBtn.setOnClickListener {
            startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body",
                "I'm okay, but my phone is nearly dead — running on my hidden reserve. Will call when I find power."))
        }
        survival.addView(smsBtn)
        val closeBtn = Button(this).apply { text = "Close reserve (re-arms on charge)" }
        closeBtn.setOnClickListener { finish() }
        survival.addView(closeBtn)
    }

    private fun setTorch(on: Boolean) {
        try {
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return
            cm.setTorchMode(id, on)
            torchOn = on
        } catch (e: Exception) {
            Toast.makeText(this, "Torch unavailable here.", Toast.LENGTH_SHORT).show()
        }
    }

    private val sosRunnable = object : Runnable {
        override fun run() {
            if (!sosOn) return
            val (on, off) = sosPattern[sosIdx % sosPattern.size]
            sosIdx++
            root.setBackgroundColor(if (on > 200) Color.WHITE else Color.BLACK)
            if (on > 0) {
                try {
                    if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
                    tone?.startTone(ToneGenerator.TONE_PROP_BEEP, on)
                } catch (_: Exception) {}
            }
            handler.postDelayed(this, (on + off).toLong())
        }
    }

    private fun startSos() { sosOn = true; sosIdx = 0; handler.post(sosRunnable) }
    private fun stopSos() {
        sosOn = false; handler.removeCallbacks(sosRunnable)
        root.setBackgroundColor(Color.BLACK)
    }

    @Deprecated("v1: keep the seal sticky")
    override fun onBackPressed() {
        if (survival.visibility == View.VISIBLE) finish()
        else Toast.makeText(this, "Sealed. Tap the ember ×5.", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        stopSos(); setTorch(false)
        try { tone?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}