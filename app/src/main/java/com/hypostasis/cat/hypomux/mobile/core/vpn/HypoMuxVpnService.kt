package com.hypostasis.cat.hypomux.mobile.core.vpn

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.hypostasis.cat.hypomux.mobile.HypoMuxApplication
import com.hypostasis.cat.hypomux.mobile.R
import com.hypostasis.cat.hypomux.mobile.core.engine.EngineService

/**
 * Captures device-wide traffic into the aggregation core. This is the mobile
 * analog of HypoMux desktop's "虚拟网卡模式" (Wintun + sing-box + WFP/route).
 *
 * Because Android has no WFP/Wintun, we use [VpnService] to grab a TUN file
 * descriptor, then hand it to a [TunStack]. Full TCP reassembly is delegated to
 * the stack (production: sing-box for Android) exactly like desktop delegates
 * to `sing-box.exe`; the bundled [NoOpTunStack] only handles DNS forwarding.
 */
class HypoMuxVpnService : VpnService() {

    private var pfd: ParcelFileDescriptor? = null
    private var stack: TunStack? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startCapture()
            ACTION_STOP -> { stopCapture(); stopSelf() }
        }
        return START_STICKY
    }

    private fun startCapture() {
        if (pfd != null) return
        val app = application as HypoMuxApplication
        val engine = app.container.engine
        if (!engine.isRunning) {
            // VpnService requires the proxy core up so the stack can route through it.
            startService(Intent(this, EngineService::class.java).putExtra(EngineService.EXTRA_MODE, "VPN_CAPTURE"))
        }
        val builder = Builder()
            .setSession("HypoMux 聚合")
            .setMtu(1500)
            .addAddress("10.10.10.1", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("223.5.5.5")
            .addDnsServer("1.1.1.1")
            .allowFamily(android.system.OsConstants.AF_INET)
        // Avoid capturing our own proxy traffic (would loop).
        builder.addDisallowedApplication(packageName)
        try {
            pfd = builder.establish()
        } catch (e: Exception) {
            Log.e(TAG, "establish failed: ${e.message}")
            stopSelf(); return
        }
        if (pfd == null) { stopSelf(); return }
        startForeground(NOTIF_ID, buildNotification())
        stack = (app.container.tunStackFactory)(engine).also { it.start(pfd!!, engine) }
        Log.i(TAG, "TUN established, capture started")
    }

    private fun stopCapture() {
        stack?.stop(); stack = null
        runCatching { pfd?.close() }; pfd = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        Log.i(TAG, "TUN torn down")
    }

    override fun onRevoke() {
        // System or user revoked VPN; tear down cleanly.
        stopCapture()
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopCapture()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    android.app.NotificationChannel(CHANNEL_ID, "VPN 聚合", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_aggregate)
            .setContentTitle("HypoMux 虚拟网卡")
            .setContentText("正在接管并聚合全网流量")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val ACTION_START = "com.hypostasis.cat.hypomux.mobile.VPN_START"
        const val ACTION_STOP = "com.hypostasis.cat.hypomux.mobile.VPN_STOP"
        private const val CHANNEL_ID = "hypomux_vpn"
        private const val NOTIF_ID = 0xA2
        private const val TAG = "HypoMux/VpnService"
    }
}
