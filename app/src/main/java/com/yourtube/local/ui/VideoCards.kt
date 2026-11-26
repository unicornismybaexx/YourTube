package com.yourtube.local.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.imageview.ShapeableImageView
import com.yourtube.local.R
import com.yourtube.local.data.VideoItem
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.formatDuration
import com.yourtube.local.util.viewsLabel

/**
 * Binds the YouTube-style video card (16:9 thumbnail, duration pill, avatar, title, metadata).
 */
object VideoCards {

    fun bind(
        view: View,
        item: VideoItem,
        onOpen: (Long) -> Unit,
        onChannel: (Long) -> Unit,
        onMore: (Long) -> Unit
    ) {
        val thumbnail = view.findViewById<ImageView>(R.id.thumbnail)
        val duration = view.findViewById<TextView>(R.id.duration)
        val avatar = view.findViewById<ShapeableImageView>(R.id.channelAvatar)
        val title = view.findViewById<TextView>(R.id.title)
        val meta = view.findViewById<TextView>(R.id.meta)
        val more = view.findViewById<ImageView>(R.id.btnVideoMore)

        title.text = item.title
        meta.text = "${item.channelName} • ${viewsLabel(item.viewCount)} • ${item.uploadDate}"

        val durationText = formatDuration(item.durationMs)
        duration.text = durationText
        duration.isVisible = durationText.isNotEmpty()

        MediaImages.load(thumbnail, item.thumbnailPath)
        MediaImages.load(avatar, item.channelAvatarPath)

        view.setOnClickListener { onOpen(item.id) }
        avatar.setOnClickListener { onChannel(item.channelId) }
        meta.setOnClickListener { onChannel(item.channelId) }
        more.setOnClickListener { onMore(item.id) }
    }
}
