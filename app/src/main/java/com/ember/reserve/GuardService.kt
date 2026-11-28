package com.ember.reserve

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder

class GuardService : Service() {
    private var tripped = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (scale > 0) level * 100 / scale else return
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val thr = getSharedPreferences("ember", MODE_PRIVATE).getInt("threshold", 15)
            updateNotification(pct, thr)
            if (pct <= thr && plugged == 0 && !tripped) {
                tripped = true
                val a = Intent(this@GuardService, ReserveActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                try { startActivity(a) } catch (_: Exception) {}
            }
            if (plugged != 0 && pct > thr + 5) tripped = false
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel("ember", "Ember Reserve", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val n = buildNotification("Guarding your reserve…", 15)
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        val f = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, f)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY

    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun buildNotification(text: String, thr: Int): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, "ember")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Ember Reserve")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(pct: Int, thr: Int) {
        getSystemService(NotificationManager::class.java).notify(1, buildNotification("🔋 $pct% · seals at $thr%", thr))
    }
}