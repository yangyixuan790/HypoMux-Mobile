package com.hypostasis.cat.hypomux.mobile.core.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.hypostasis.cat.hypomux.mobile.HypoMuxApplication
import com.hypostasis.cat.hypomux.mobile.MainActivity
import com.hypostasis.cat.hypomux.mobile.R
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode

/**
 * Foreground service that owns the live [AggregationEngine]. Keeping the proxy
 * core in a foreground service is what lets aggregation continue while the app
 * is backgrounded — analogous to HypoMux desktop running `hypomux-engine` as a
 * separate process.
 */
class EngineService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val modeName = intent?.getStringExtra(EXTRA_MODE) ?: EngineMode.PROXY.name
        val mode = runCatching { EngineMode.valueOf(modeName) }.getOrDefault(EngineMode.PROXY)
        when (intent?.action) {
            ACTION_START -> startEngine(mode)
            ACTION_STOP -> { stopEngine(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_STICKY
    }

    private fun startEngine(mode: EngineMode) {
        val notif = buildNotification(if (mode == EngineMode.VPN_CAPTURE) "虚拟网卡模式" else "系统代理模式")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        val app = application as HypoMuxApplication
        app.container.engine.start(mode)
        if (mode == EngineMode.VPN_CAPTURE) {
            // The user must grant VPN consent via the system activity; EngineService
            // only flips its own flag here. MainActivity triggers the consent flow.
            app.container.vpnCaptureRequested = true
        }
        Log.i(TAG, "engine started in $mode")
    }

    private fun stopEngine() {
        val app = application as HypoMuxApplication
        app.container.engine.stop()
        app.container.vpnCaptureRequested = false
    }

    private fun buildNotification(modeText: String): Notification {
        ensureChannel()
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, EngineService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_aggregate)
            .setContentTitle("HypoMux 聚合运行中")
            .setContentText("已启用 $modeText · 正在多网卡分流")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(R.drawable.ic_stat_stop, "停止", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID, "聚合引擎", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "HypoMux 多网卡聚合引擎运行状态"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        const val EXTRA_MODE = "engine_mode"
        const val ACTION_START = "com.hypostasis.cat.hypomux.mobile.START"
        const val ACTION_STOP = "com.hypostasis.cat.hypomux.mobile.STOP"
        private const val CHANNEL_ID = "hypomux_engine"
        private const val NOTIF_ID = 0xA1
        private const val TAG = "HypoMux/EngineService"
    }
}
