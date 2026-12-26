package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ClipboardItemEntity::class,
        QuickContactEntity::class,
        PendingActionEntity::class,
        SharedFileEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class BridgeDatabase : RoomDatabase() {
    abstract fun bridgeDao(): BridgeDao

    companion object {
        @Volatile
        private var INSTANCE: BridgeDatabase? = null

        fun getInstance(context: Context): BridgeDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BridgeDatabase::class.java,
                    "phonebridge.db",
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
