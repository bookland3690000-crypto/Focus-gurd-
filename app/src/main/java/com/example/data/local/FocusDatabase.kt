package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WebsiteRuleEntity::class,
        YouTubeChannelRuleEntity::class,
        YouTubeVideoRuleEntity::class,
        KeywordRuleEntity::class,
        FocusSessionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun websiteRuleDao(): WebsiteRuleDao
    abstract fun youtubeChannelRuleDao(): YouTubeChannelRuleDao
    abstract fun youtubeVideoRuleDao(): YouTubeVideoRuleDao
    abstract fun keywordRuleDao(): KeywordRuleDao
    abstract fun focusSessionDao(): FocusSessionDao

    companion object {
        @Volatile
        private var INSTANCE: FocusDatabase? = null

        fun getInstance(context: Context): FocusDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FocusDatabase::class.java,
                    "focus_guard.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
