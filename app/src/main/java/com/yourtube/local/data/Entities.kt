package com.yourtube.local.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "channels")
data class Channel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val handle: String,
    val subscriberCount: String,
    val description: String = "",
    val avatarPath: String? = null,
    val bannerPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "videos",
    foreignKeys = [
        ForeignKey(
            entity = Channel::class,
            parentColumns = ["id"],
            childColumns = ["channelId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("channelId")]
)
data class Video(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelId: Long,
    val title: String,
    val description: String = "",
    val filePath: String,
    val thumbnailPath: String? = null,
    val viewCount: String = "0",
    val uploadDate: String = "Just now",
    val likeCount: String = "0",
    val durationMs: Long = 0,
    val liked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "comments",
    foreignKeys = [
        ForeignKey(
            entity = Video::class,
            parentColumns = ["id"],
            childColumns = ["videoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("videoId"), Index("parentId")]
)
data class Comment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: Long,
    val parentId: Long? = null,
    val authorName: String,
    val authorHandle: String,
    val avatarPath: String? = null,
    val text: String,
    val timestamp: String = "now",
    val likeCount: String = "0",
    val liked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class WatchHistory(
    @PrimaryKey val videoId: Long,
    val watchedAt: Long = System.currentTimeMillis()
)

/**
 * Read model used by every video list: the video joined with its channel.
 */
data class VideoItem(
    val id: Long,
    val title: String,
    val description: String,
    val thumbnailPath: String?,
    val filePath: String,
    val viewCount: String,
    val uploadDate: String,
    val likeCount: String,
    val liked: Boolean,
    val durationMs: Long,
    val channelId: Long,
    val channelName: String,
    val channelHandle: String,
    val channelAvatarPath: String?
)
