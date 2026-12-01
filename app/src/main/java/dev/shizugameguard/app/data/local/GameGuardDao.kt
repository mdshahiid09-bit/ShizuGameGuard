package dev.shizugameguard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameGuardDao {

    @Query("SELECT * FROM selected_games ORDER BY appLabel ASC")
    fun observeSelectedGames(): Flow<List<SelectedGameEntity>>

    @Query("SELECT * FROM selected_games")
    suspend fun getSelectedGames(): List<SelectedGameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGame(game: SelectedGameEntity)

    @Query("DELETE FROM selected_games WHERE packageName = :packageName")
    suspend fun deleteGame(packageName: String)

    @Query("SELECT * FROM restricted_apps ORDER BY appLabel ASC")
    fun observeRestrictedApps(): Flow<List<RestrictedAppEntity>>

    @Query("SELECT * FROM restricted_apps")
    suspend fun getRestrictedApps(): List<RestrictedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRestrictedApp(app: RestrictedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRestrictedApps(apps: List<RestrictedAppEntity>)

    @Query("DELETE FROM restricted_apps WHERE packageName = :packageName")
    suspend fun deleteRestrictedApp(packageName: String)

    @Query("SELECT * FROM active_snapshots ORDER BY appLabel ASC")
    fun observeActiveSnapshots(): Flow<List<ActiveSnapshotEntity>>

    @Query("SELECT * FROM active_snapshots")
    suspend fun getActiveSnapshots(): List<ActiveSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshots(snapshots: List<ActiveSnapshotEntity>)

    @Query("DELETE FROM active_snapshots")
    suspend fun clearSnapshots()

    @Query("SELECT * FROM session_logs ORDER BY startedAt DESC LIMIT 50")
    fun observeSessionLogs(): Flow<List<SessionLogEntity>>

    @Insert
    suspend fun insertSessionLog(log: SessionLogEntity): Long

    @Query("UPDATE session_logs SET endedAt = :endedAt, restoredCount = :restoredCount WHERE id = :id")
    suspend fun completeSessionLog(id: Long, endedAt: Long, restoredCount: Int)
}
