package dev.shizugameguard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SelectedGameEntity::class,
        RestrictedAppEntity::class,
        ActiveSnapshotEntity::class,
        SessionLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GameGuardDatabase : RoomDatabase() {
    abstract fun dao(): GameGuardDao

    companion object {
        fun create(context: Context): GameGuardDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                GameGuardDatabase::class.java,
                "shizu_game_guard.db"
            ).build()
        }
    }
}
