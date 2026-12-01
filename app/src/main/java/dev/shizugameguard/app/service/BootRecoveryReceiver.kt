package dev.shizugameguard.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.shizugameguard.app.ShizuGameGuardApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val app = context.applicationContext as? ShizuGameGuardApp ?: run {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.container.repository
                val settings = repo.settings.first()
                if (repo.hasPendingSnapshots()) {
                    // Wait briefly for Shizuku binder if started on boot
                    delay(4000L)
                    app.container.shizukuManager.refreshState()
                    repo.restoreAllFromSnapshots()
                }
                if (settings.autoGuardEnabled) {
                    GameGuardService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
