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
import android.os.Build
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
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
                    repo.restoreAllFromSnapshots()
                    updateNotification("Watching for games", "Background apps restored to normal")
                }
                return START_STICKY
            }

            else -> {
                startForegroundCompat(
                    buildNotification(
                        title = "ShizuGameGuard Active",
                        text = "Watching for selected games"
                    )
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
            val prefs = repo.settings.first()
            val machine = GameGuardStateMachine(exitDebounceMs = prefs.exitDebounceSeconds * 1000L)

            while (isActive) {
                val fgPkg = queryForegroundPackage()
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
                            updateNotification(
                                title = "Game Mode Active: ${game.appLabel}",
                                text = "$count background apps restricted. Will restore on exit."
                            )
                        }
                    }

                    is GameGuardStateMachine.Action.RestoreNormal -> {
                        val restored = repo.restoreAllFromSnapshots()
                        updateNotification(
                            title = "ShizuGameGuard Active",
                            text = "Restored $restored apps to normal. Watching for games."
                        )
                    }

                    GameGuardStateMachine.Action.None -> Unit
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun queryForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 10_000L, now)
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

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
