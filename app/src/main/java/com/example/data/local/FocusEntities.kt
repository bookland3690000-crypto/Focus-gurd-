package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "website_rules")
data class WebsiteRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val isAllowed: Boolean,
    val includeSubdomains: Boolean = true,
    val note: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "youtube_channel_rules")
data class YouTubeChannelRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelIdentifier: String,
    val displayName: String,
    val sourceUrl: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "youtube_video_rules")
data class YouTubeVideoRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val videoUrl: String,
    val title: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "keyword_rules")
data class KeywordRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val isAllowedException: Boolean = false,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionType: String,
    val plannedMinutes: Int,
    val actualSeconds: Int,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val dateKey: String,
    val completed: Boolean,
    val protectionMode: String
)
