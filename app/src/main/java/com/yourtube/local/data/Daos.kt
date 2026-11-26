package com.yourtube.local.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChannelDao {

    @Query("SELECT * FROM channels ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<Channel>>

    @Query("SELECT * FROM channels ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<Channel>

    @Query("SELECT * FROM channels WHERE id = :id")
    fun observeById(id: Long): Flow<Channel?>

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun getById(id: Long): Channel?

    @Insert
    suspend fun insert(channel: Channel): Long

    @Update
    suspend fun update(channel: Channel)

    @Query("DELETE FROM channels WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun count(): Int
}

@Dao
interface VideoDao {

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId ORDER BY v.createdAt DESC"
    )
    fun observeAll(): Flow<List<VideoItem>>

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId WHERE v.channelId = :channelId " +
            "ORDER BY v.createdAt DESC"
    )
    fun observeByChannel(channelId: Long): Flow<List<VideoItem>>

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId WHERE v.liked = 1 ORDER BY v.createdAt DESC"
    )
    fun observeLiked(): Flow<List<VideoItem>>

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId JOIN history h ON h.videoId = v.id " +
            "ORDER BY h.watchedAt DESC"
    )
    fun observeHistory(): Flow<List<VideoItem>>

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId WHERE v.id = :id"
    )
    fun observeItem(id: Long): Flow<VideoItem?>

    @Query(
        "SELECT v.id AS id, v.title AS title, v.description AS description, v.thumbnailPath AS thumbnailPath, v.filePath AS filePath, " +
            "v.viewCount AS viewCount, v.uploadDate AS uploadDate, v.likeCount AS likeCount, v.liked AS liked, " +
            "v.durationMs AS durationMs, c.id AS channelId, c.name AS channelName, c.handle AS channelHandle, " +
            "c.avatarPath AS channelAvatarPath " +
            "FROM videos v JOIN channels c ON c.id = v.channelId " +
            "WHERE v.title LIKE '%' || :query || '%' OR v.description LIKE '%' || :query || '%' " +
            "OR c.name LIKE '%' || :query || '%' OR c.handle LIKE '%' || :query || '%' " +
            "ORDER BY v.createdAt DESC"
    )
    fun search(query: String): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun get(id: Long): Video?

    @Query("SELECT * FROM videos WHERE channelId = :channelId")
    suspend fun getAllForChannel(channelId: Long): List<Video>

    @Insert
    suspend fun insert(video: Video): Long

    @Update
    suspend fun update(video: Video)

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE videos SET liked = :liked WHERE id = :id")
    suspend fun setLiked(id: Long, liked: Boolean)

    @Query("SELECT COUNT(*) FROM videos")
    suspend fun count(): Int
}

@Dao
interface CommentDao {

    @Query("SELECT * FROM comments WHERE videoId = :videoId ORDER BY createdAt ASC")
    fun observeForVideo(videoId: Long): Flow<List<Comment>>

    @Query("SELECT * FROM comments WHERE id = :id")
    suspend fun get(id: Long): Comment?

    @Insert
    suspend fun insert(comment: Comment): Long

    @Update
    suspend fun update(comment: Comment)

    @Query("DELETE FROM comments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM comments WHERE parentId = :parentId")
    suspend fun deleteReplies(parentId: Long)

    @Query("UPDATE comments SET liked = :liked WHERE id = :id")
    suspend fun setLiked(id: Long, liked: Boolean)
}

@Dao
interface HistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(entry: WatchHistory)

    @Query("DELETE FROM history WHERE videoId = :videoId")
    suspend fun remove(videoId: Long)

    @Query("DELETE FROM history")
    suspend fun clear()
}
