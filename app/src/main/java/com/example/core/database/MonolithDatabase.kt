package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        InstanceEntity::class,
        AccountEntity::class,
        InstalledContentEntity::class,
        ControlLayoutEntity::class,
        LauncherSettingsEntity::class,
        ApiCacheEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MonolithDatabase : RoomDatabase() {
    abstract fun instanceDao(): InstanceDao
    abstract fun accountDao(): AccountDao
    abstract fun contentDao(): ContentDao
    abstract fun controlLayoutDao(): ControlLayoutDao
    abstract fun settingsDao(): SettingsDao
    abstract fun apiCacheDao(): ApiCacheDao

    companion object {
        @Volatile
        private var INSTANCE: MonolithDatabase? = null

        fun getInstance(context: Context): MonolithDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MonolithDatabase::class.java,
                    "monolith_launcher.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
