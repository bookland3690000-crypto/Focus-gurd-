package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WebsiteRuleDao {
    @Query("SELECT * FROM website_rules ORDER BY isAllowed ASC, createdAt DESC")
    fun observeAll(): Flow<List<WebsiteRuleEntity>>

    @Query("SELECT * FROM website_rules")
    suspend fun getAllOnce(): List<WebsiteRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: WebsiteRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<WebsiteRuleEntity>)

    @Update
    suspend fun update(rule: WebsiteRuleEntity)

    @Delete
    suspend fun delete(rule: WebsiteRuleEntity)

    @Query("SELECT COUNT(*) FROM website_rules")
    suspend fun count(): Int
}

@Dao
interface YouTubeChannelRuleDao {
    @Query("SELECT * FROM youtube_channel_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<YouTubeChannelRuleEntity>>

    @Query("SELECT * FROM youtube_channel_rules")
    suspend fun getAllOnce(): List<YouTubeChannelRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: YouTubeChannelRuleEntity): Long

    @Update
    suspend fun update(rule: YouTubeChannelRuleEntity)

    @Delete
    suspend fun delete(rule: YouTubeChannelRuleEntity)
}

@Dao
interface YouTubeVideoRuleDao {
    @Query("SELECT * FROM youtube_video_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<YouTubeVideoRuleEntity>>

    @Query("SELECT * FROM youtube_video_rules")
    suspend fun getAllOnce(): List<YouTubeVideoRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: YouTubeVideoRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<YouTubeVideoRuleEntity>)

    @Delete
    suspend fun delete(rule: YouTubeVideoRuleEntity)
}

@Dao
interface KeywordRuleDao {
    @Query("SELECT * FROM keyword_rules ORDER BY isAllowedException ASC, keyword ASC")
    fun observeAll(): Flow<List<KeywordRuleEntity>>

    @Query("SELECT * FROM keyword_rules")
    suspend fun getAllOnce(): List<KeywordRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: KeywordRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<KeywordRuleEntity>)

    @Update
    suspend fun update(rule: KeywordRuleEntity)

    @Delete
    suspend fun delete(rule: KeywordRuleEntity)

    @Query("SELECT COUNT(*) FROM keyword_rules")
    suspend fun count(): Int
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY endedAtEpochMs DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY endedAtEpochMs DESC")
    suspend fun getAllOnce(): List<FocusSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSessionEntity): Long
}
