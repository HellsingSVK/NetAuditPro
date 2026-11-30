package com.netaudit.pro.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.netaudit.pro.data.WifiScannerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NetworkWatchdogService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var wifiScanner: WifiScannerManager
    private var alertedEvilTwins = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        wifiScanner = WifiScannerManager(this)
        createChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NetAudit Pro – Strážca siete aktívny")
            .setContentText("Monitorujem Evil Twin útoky a bezdrôtové hrozby na pozadí")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        startForeground(1001, notification)

        serviceScope.launch {
            while (isActive) {
                try {
                    val nets = wifiScanner.triggerScanAndGetResults(null)
                    nets.filter { it.isEvilTwinSuspect }.forEach { evil ->
                        if (alertedEvilTwins.add(evil.bssid)) {
                            sendAlert(
                                "POZOR: Detekovaný Evil Twin útok!",
                                "Sieť '${evil.ssid}' (${evil.bssid}) má podozrivé duplicitné vysielanie!"
                            )
                        }
                    }
                } catch (_: Exception) {}
                delay(15_000)
            }
        }
    }

    private fun sendAlert(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        nm.notify(System.currentTimeMillis().toInt(), notif)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NetAudit Strážca Siete",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "netaudit_watchdog_channel"
    }
}
