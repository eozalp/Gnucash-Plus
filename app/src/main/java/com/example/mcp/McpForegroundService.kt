package com.example.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping the Embedded MCP Server alive in the background with:
 * - A persistent ongoing notification showing the active endpoint & pending Human Review count
 *   (never exposing the Bearer token).
 * - One-tap "Stop" notification action and tap-to-open navigation directly into the MCP screen.
 * - Optional CPU Partial WakeLock (and Wi-Fi Lock in LAN mode) released cleanly on stop/destroy.
 */
class McpForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val controller: McpServiceController by lazy {
        McpServiceController.getInstance(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                controller.stopServer(applicationContext, disableInConfig = true)
                releaseLocks()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (!controller.config.value.enabled && !controller.runtimeState.value.isRunning) {
                    releaseLocks()
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            else -> {
                // ACTION_START or START_STICKY restart (null intent)
                if (!controller.config.value.enabled) {
                    releaseLocks()
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!controller.runtimeState.value.isRunning) {
                    val result = controller.server.start(controller.config.value)
                    if (result.isFailure) {
                        releaseLocks()
                        stopSelf()
                        return START_NOT_STICKY
                    }
                }
            }
        }

        // Always promote immediately to Foreground Service (Android 12+ requirement)
        val config = controller.config.value
        val runtime = controller.runtimeState.value
        val pendingCount = controller.pendingActions.value.count { it.status == McpActionStatus.PENDING }
        syncLocks(config)
        controller.server.updateBackgroundStatus(
            foregroundServiceActive = true,
            wakeLockHeld = wakeLock?.isHeld == true
        )

        val notification = buildNotification(config, runtime, pendingCount)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)

        startObservingState()
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ dataSync FGS timeout safeguard: release locks & stop cleanly instead of throwing
        releaseLocks()
        controller.server.updateBackgroundStatus(foregroundServiceActive = false, wakeLockHeld = false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        serviceScope.cancel()
        releaseLocks()
        controller.server.updateBackgroundStatus(foregroundServiceActive = false, wakeLockHeld = false)
        super.onDestroy()
    }

    private fun startObservingState() {
        if (stateObserverJob != null) return
        stateObserverJob = serviceScope.launch {
            combine(
                controller.config,
                controller.runtimeState,
                controller.pendingActions
            ) { cfg, runtime, actions ->
                Triple(cfg, runtime, actions.count { it.status == McpActionStatus.PENDING })
            }.collect { (cfg, runtime, pendingCount) ->
                if (!runtime.isRunning && !cfg.enabled) {
                    releaseLocks()
                    ServiceCompat.stopForeground(this@McpForegroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }
                syncLocks(cfg)
                val wakeHeld = wakeLock?.isHeld == true
                if (runtime.wakeLockHeld != wakeHeld || !runtime.foregroundServiceActive) {
                    controller.server.updateBackgroundStatus(
                        foregroundServiceActive = true,
                        wakeLockHeld = wakeHeld
                    )
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, buildNotification(cfg, runtime, pendingCount))
            }
        }
    }

    private fun syncLocks(config: McpServerConfig) {
        if (config.keepAwakeWithWakeLock) {
            acquireCpuWakeLock()
            if (config.bindMode == McpBindMode.LAN_WIFI) {
                acquireWifiLock()
            } else {
                releaseWifiLock()
            }
        } else {
            releaseLocks()
        }
    }

    private fun acquireCpuWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = wakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKE_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
            }.also { wakeLock = it }
            if (!lock.isHeld) {
                // Acquire with 6-hour safety timeout; refreshed automatically on state changes
                lock.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }
    }

    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val lock = wifiLock ?: wm.createWifiLock(mode, WIFI_LOCK_TAG).apply {
                setReferenceCounted(false)
            }.also { wifiLock = it }
            if (!lock.isHeld) {
                lock.acquire()
            }
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        }
        wifiLock = null
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
        releaseWifiLock()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val isTr = controller.isTurkishLanguage()
        val channel = NotificationChannel(
            CHANNEL_ID,
            if (isTr) "MCP Sunucusu (Arka Plan)" else "MCP Server (Background)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = if (isTr) {
                "Gömülü MCP sunucusu açıkken kalıcı durum bildirimi gösterir ve uygulamanın uyumasını engeller."
            } else {
                "Shows a persistent status notification while the embedded MCP server is running and keeps it awake."
            }
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(
        config: McpServerConfig,
        runtime: McpServerRuntimeState,
        pendingReviewCount: Int
    ): Notification {
        val isTr = controller.isTurkishLanguage()
        val host = when {
            config.bindMode == McpBindMode.LAN_WIFI && !runtime.lanIpAddress.isNullOrBlank() -> runtime.lanIpAddress
            else -> "127.0.0.1"
        }
        val endpoint = "$host:${runtime.boundPort}"
        val scopeLabel = if (config.bindMode == McpBindMode.LAN_WIFI) "Wi-Fi/LAN" else "Localhost"

        val title = if (isTr) "MCP Sunucusu Açık ($scopeLabel)" else "MCP Server Active ($scopeLabel)"
        val contentText = buildString {
            append(endpoint)
            if (pendingReviewCount > 0) {
                append(
                    if (isTr) " · $pendingReviewCount onay bekliyor"
                    else " · $pendingReviewCount awaiting review"
                )
            } else if (config.keepAwakeWithWakeLock) {
                append(if (isTr) " · Uyanık tutma aktif" else " · Keep-awake active")
            }
        }

        val bigText = buildString {
            append(
                if (isTr) "Adres: http://$endpoint/mcp"
                else "Endpoint: http://$endpoint/mcp"
            )
            append('\n')
            append(
                if (isTr) "İşlenen istek: ${runtime.totalRequestsHandled}"
                else "Requests handled: ${runtime.totalRequestsHandled}"
            )
            if (pendingReviewCount > 0) {
                append('\n')
                append(
                    if (isTr) "İnsan onayı bekleyen işlem: $pendingReviewCount"
                    else "Pending human review actions: $pendingReviewCount"
                )
            }
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_MCP_SERVER
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_MCP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, McpForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP_MCP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mcp_notification)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openPendingIntent)
            .addAction(
                0,
                if (isTr) "Sunucuyu Durdur" else "Stop Server",
                stopPendingIntent
            )

        if (pendingReviewCount > 0) {
            builder.addAction(
                0,
                if (isTr) "Onayla / İncele ($pendingReviewCount)" else "Review ($pendingReviewCount)",
                openPendingIntent
            )
        }

        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "mcp_server_channel"
        const val NOTIFICATION_ID = 41087
        const val ACTION_START = "com.example.mcp.ACTION_START_FOREGROUND"
        const val ACTION_STOP = "com.example.mcp.ACTION_STOP_FOREGROUND"
        const val ACTION_REFRESH = "com.example.mcp.ACTION_REFRESH_NOTIFICATION"
        const val ACTION_OPEN_MCP_SERVER = "com.example.ACTION_OPEN_MCP_SERVER"

        private const val REQ_OPEN_MCP = 41088
        private const val REQ_STOP_MCP = 41089
        private const val WAKE_LOCK_TAG = "GnuCashPocketPlus:McpServerWakeLock"
        private const val WIFI_LOCK_TAG = "GnuCashPocketPlus:McpServerWifiLock"
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L // 6 hours max per acquire
    }
}
