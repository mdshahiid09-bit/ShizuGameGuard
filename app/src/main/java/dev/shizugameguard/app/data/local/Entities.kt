package dev.shizugameguard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "selected_games")
data class SelectedGameEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "restricted_apps")
data class RestrictedAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val uid: Int,
    val blockBackgroundExec: Boolean = true,
    val blockBackgroundNet: Boolean = true,
    val forceStopOnLaunch: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * Captures the exact pre-game AppOps & NetPolicy state of a restricted app
 * so it can be cleanly restored when the user exits the game or after a reboot.
 */
@Entity(tableName = "active_snapshots")
data class ActiveSnapshotEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val uid: Int,
    val prevRunInBackground: String,
    val prevRunAnyInBackground: String,
    val prevWakeLock: String,
    val prevNetRestricted: Boolean,
    val capturedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "session_logs")
data class SessionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gamePackage: String,
    val gameLabel: String,
    val restrictedCount: Int,
    val restoredCount: Int,
    val startedAt: Long,
    val endedAt: Long? = null
)
