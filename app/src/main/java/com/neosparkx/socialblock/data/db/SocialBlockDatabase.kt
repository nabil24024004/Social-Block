package com.neosparkx.socialblock.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UsageEventEntity::class,
        FocusSessionEntity::class,
        SleepNightEntity::class,
        AwardUnlockEntity::class,
        KidProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SocialBlockDatabase : RoomDatabase() {
    abstract fun dao(): SocialBlockDao

    companion object {
        @Volatile
        private var instance: SocialBlockDatabase? = null

        fun getInstance(context: Context): SocialBlockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SocialBlockDatabase::class.java,
                    "socialblock_offline.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
