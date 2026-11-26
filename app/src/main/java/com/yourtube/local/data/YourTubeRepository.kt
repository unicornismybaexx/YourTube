package com.yourtube.local.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Everything YourTube stores lives under `context.filesDir/yourtube_media/`:
 *
 *  - videos/     imported local video files
 *  - thumbnails/ custom thumbnails
 *  - avatars/    channel and commenter profile pictures
 *  - banners/    channel banners
 */
class YourTubeRepository(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: AppDatabase = AppDatabase.get(appContext)

    val channels: ChannelDao get() = database.channelDao()
    val videos: VideoDao get() = database.videoDao()
    val comments: CommentDao get() = database.commentDao()
    val history: HistoryDao get() = database.historyDao()

    val mediaRoot: File
        get() = File(appContext.filesDir, "yourtube_media").apply { if (!exists()) mkdirs() }

    fun mediaFolder(name: String): File =
        File(mediaRoot, name).apply { if (!exists()) mkdirs() }

    /**
     * Copies a document picked through the Storage Access Framework into internal storage so
     * playback survives the original file being moved or deleted.
     */
    suspend fun importFile(uri: Uri, folder: String, baseName: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val directory = mediaFolder(folder)
                val extension = extensionOf(uri)
                val target = File(directory, "$baseName-${System.currentTimeMillis()}$extension")
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: return@runCatching null
                input.use { source ->
                    target.outputStream().use { sink -> source.copyTo(sink, DEFAULT_BUFFER_SIZE) }
                }
                target.absolutePath
            }.getOrNull()
        }

    suspend fun durationOf(uri: Uri): Long = withContext(Dispatchers.IO) {
        readDuration { retriever -> retriever.setDataSource(appContext, uri) }
    }

    suspend fun durationOfFile(path: String): Long = withContext(Dispatchers.IO) {
        readDuration { retriever -> retriever.setDataSource(path) }
    }

    private fun readDuration(source: (MediaMetadataRetriever) -> Unit): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            source(retriever)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (error: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun displayName(uri: Uri): String {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) return cursor.getString(index)
                    }
                }
        }
        return uri.lastPathSegment ?: "video"
    }

    fun extensionOf(uri: Uri): String {
        val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
        val extension = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        if (!extension.isNullOrBlank()) return ".$extension"
        return when {
            mime?.startsWith("video/") == true -> ".mp4"
            mime?.startsWith("image/") == true -> ".jpg"
            else -> ".bin"
        }
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    suspend fun deleteVideo(video: Video) = withContext(Dispatchers.IO) {
        deleteFile(video.filePath)
        deleteFile(video.thumbnailPath)
        history.remove(video.id)
        videos.deleteById(video.id)
    }

    suspend fun deleteChannel(channelId: Long) = withContext(Dispatchers.IO) {
        channels.getById(channelId)?.let { channel ->
            deleteFile(channel.avatarPath)
            deleteFile(channel.bannerPath)
        }
        videos.getAllForChannel(channelId).forEach { video ->
            deleteFile(video.filePath)
            deleteFile(video.thumbnailPath)
            history.remove(video.id)
        }
        channels.deleteById(channelId)
    }

    suspend fun deleteCommentThread(comment: Comment) = withContext(Dispatchers.IO) {
        comments.deleteReplies(comment.id)
        comments.deleteById(comment.id)
    }
}
