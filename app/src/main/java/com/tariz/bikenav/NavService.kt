package com.tariz.bikenav

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.*
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

// Keeps CPU and Wi-Fi awake and sends the turn-by-turn picture
class NavService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("nav", "Turn-by-turn", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "nav")
            .setContentTitle("BikeNav turn-by-turn is on")
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(2, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(2, note)
        }

        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bikenav:nav")
            .apply { acquire(6 * 60 * 60 * 1000L) }
        @Suppress("DEPRECATION")
        wifi = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bikenav:wifi")
            .apply { acquire() }

        running = true
        val ip = intent.getStringExtra("ip").orEmpty()
        worker = thread { send(ip) }
        return START_NOT_STICKY
    }

    private fun send(ip: String) {
        while (running) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, 5000), 3000)
                    val out = DataOutputStream(s.getOutputStream())
                    while (running) {
                        NavListener.frame?.let {
                            out.writeInt(it.size)
                            out.write(it)
                            out.flush()
                        }
                        Thread.sleep(1000)
                    }
                }
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {
                try { Thread.sleep(1000) } catch (i: InterruptedException) { return }
            }
        }
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        wake?.let { if (it.isHeld) it.release() }
        wifi?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
