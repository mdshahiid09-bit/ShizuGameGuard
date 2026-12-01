package dev.shizugameguard.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dev.shizugameguard.app.MainActivity
import dev.shizugameguard.app.R
import dev.shizugameguard.app.ShizuGameGuardApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameGuardService : Service() {

    companion object {
        const val ACTION_START = "dev.shizugameguard.app.action.START_GUARD"
        const val ACTION_STOP = "dev.shizugameguard.app.action.STOP_GUARD"
        const val ACTION_RESTORE_NOW = "dev.shizugameguard.app.action.RESTORE_NOW"

        private const val CHANNEL_ID = "shizu_game_guard_channel"
        private const val NOTIFICATION_ID = 2001
        private const val POLL_INTERVAL_MS = 1500L

        fun start(context: Context) {
            val intent = Intent(context, GameGuardService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, GameGuardService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var lastKnownForegroundPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                scope.launch {
                    val repo = (application as ShizuGameGuardApp).container.repository
                    if (repo.hasPendingSnapshots()) {
                        repo.restoreAllFromSnapshots()
                    }
                    repo.setAutoGuardEnabled(false)
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_RESTORE_NOW -> {
                scope.launch {
                    val repo = (application as ShizuGameGuardApp).container.repository
                    val count = repo.restoreAllFromSnapshots()
                    val msg = if (count >= 0) {
                        "Restored $count apps to normal"
                    } else {
                        "Shizuku disconnected — open app to reconnect & restore"
                    }
                    updateNotification("ShizuGameGuard", msg)
                }
                return START_STICKY
            }

            else -> {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("ShizuGameGuard Active", "Watching for selected games"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
                startMonitoringLoop()
                return START_STICKY
            }
        }
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch(Dispatchers.Default) {
            val container = (application as ShizuGameGuardApp).container
            val repo = container.repository
            val shizuku = container.shizukuManager
            val prefs = repo.settings.first()
            val machine = GameGuardStateMachine(exitDebounceMs = prefs.exitDebounceSeconds * 1000L)

            while (isActive) {
                val svc = shizuku.getService()
                if (svc == null) {
                    shizuku.refreshState()
                }

                // Prefer Shizuku `dumpsys activity/window` for 100% accurate live foreground detection
                val shizukuFg = runCatching { svc?.foregroundPackage }.getOrNull()
                val fgPkg = shizukuFg ?: queryForegroundPackageFallback()

                val games = repo.getSelectedGamesSnapshot()
                val watchedMap = games.associateBy { it.packageName }

                when (val action = machine.onForegroundPackageObserved(
                    foregroundPackage = fgPkg,
                    watchedGames = watchedMap.keys,
                    nowMs = System.currentTimeMillis()
                )) {
                    is GameGuardStateMachine.Action.ActivateGame -> {
                        val game = watchedMap[action.gamePackage]
                        if (game != null) {
                            val count = repo.activateGameMode(game)
                            if (count >= 0) {
                                updateNotification(
                                    title = "Game Mode Active: ${game.appLabel}",
                                    text = "$count apps restricted • Will auto-restore on exit"
                                )
                            } else {
                                machine.reset()
                                updateNotification(
                                    title = "Shizuku Disconnected",
                                    text = "Tap to reconnect Shizuku and protect your session"
                                )
                            }
                        }
                    }

                    is GameGuardStateMachine.Action.RestoreNormal -> {
                        val restored = repo.restoreAllFromSnapshots()
                        if (restored >= 0) {
                            updateNotification(
                                title = "ShizuGameGuard Active",
                                text = "Restored $restored apps to normal. Watching for games."
                            )
                        } else {
                            updateNotification(
                                title = "Restore Pending (Shizuku Offline)",
                                text = "Reconnect Shizuku to restore restricted apps."
                            )
                        }
                    }

                    GameGuardStateMachine.Action.None -> Unit
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun queryForegroundPackageFallback(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 60_000L, now)
        val event = UsageEvents.Event()
        var latestPkg = lastKnownForegroundPackage
        var latestTs = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp >= latestTs) {
                latestTs = event.timeStamp
                latestPkg = event.packageName
            }
        }
        lastKnownForegroundPackage = latestPkg
        return latestPkg
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val restoreIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GameGuardService::class.java).apply { action = ACTION_RESTORE_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Restore All", restoreIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ShizuGameGuard Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Monitors active game state and auto-restores background apps."
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
