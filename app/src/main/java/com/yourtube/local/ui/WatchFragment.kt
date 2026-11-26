package com.yourtube.local.ui

import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.imageview.ShapeableImageView
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.data.Comment
import com.yourtube.local.data.VideoItem
import com.yourtube.local.data.WatchHistory
import com.yourtube.local.ui.adapters.CommentAdapter
import com.yourtube.local.ui.adapters.CommentRow
import com.yourtube.local.ui.dialogs.CommentEditorSheet
import com.yourtube.local.ui.dialogs.VideoEditorSheet
import com.yourtube.local.ui.widgets.AmbientGlowView
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.likeLabel
import kotlinx.coroutines.launch
import java.io.File

class WatchFragment : Fragment(R.layout.fragment_watch) {

    companion object {
        private const val ARG_ID = "videoId"

        fun newInstance(videoId: Long): WatchFragment =
            WatchFragment().apply { arguments = Bundle().apply { putLong(ARG_ID, videoId) } }
    }

    private var videoId = 0L
    private var item: VideoItem? = null
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private lateinit var commentsAdapter: CommentAdapter
    private var descriptionExpanded = false
    private var subscribed = false
    private var ambientApplied = false

    private val repo by lazy { YourTube.repo(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        videoId = requireArguments().getLong(ARG_ID)
        playerView = view.findViewById(R.id.playerView)
        val glow = view.findViewById<AmbientGlowView>(R.id.watchGlow)
        val title = view.findViewById<TextView>(R.id.watchTitle)
        val meta = view.findViewById<TextView>(R.id.watchMeta)
        val avatar = view.findViewById<ShapeableImageView>(R.id.watchAvatar)
        val channelName = view.findViewById<TextView>(R.id.watchChannelName)
        val channelMeta = view.findViewById<TextView>(R.id.watchChannelMeta)
        val subscribe = view.findViewById<MaterialButton>(R.id.btnSubscribe)
        val like = view.findViewById<MaterialButton>(R.id.btnLike)
        val description = view.findViewById<TextView>(R.id.videoDescription)
        val expand = view.findViewById<TextView>(R.id.btnExpandDescription)
        val descriptionBox = view.findViewById<View>(R.id.descriptionBox)
        val commentsList = view.findViewById<RecyclerView>(R.id.commentsList)
        val commentsHeader = view.findViewById<TextView>(R.id.commentsHeader)
        val commentsEmpty = view.findViewById<TextView>(R.id.commentsEmpty)

        commentsAdapter = CommentAdapter(
            onLike = { comment ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.comments.setLiked(comment.id, !comment.liked)
                }
            },
            onReply = { comment ->
                CommentEditorSheet.reply(videoId, comment.id)
                    .show(childFragmentManager, "comment-editor")
            },
            onEdit = { comment ->
                CommentEditorSheet.edit(comment).show(childFragmentManager, "comment-editor")
            },
            onDelete = { comment -> confirmDeleteComment(comment) }
        )
        commentsList.layoutManager = LinearLayoutManager(requireContext())
        commentsList.adapter = commentsAdapter

        view.findViewById<View>(R.id.addCommentRow).setOnClickListener {
            CommentEditorSheet.create(videoId).show(childFragmentManager, "comment-editor")
        }
        view.findViewById<View>(R.id.btnWatchEdit).setOnClickListener {
            VideoEditorSheet.edit(videoId).show(childFragmentManager, "video-editor")
        }

        subscribe.setOnClickListener {
            subscribed = !subscribed
            subscribe.setText(if (subscribed) R.string.subscribed else R.string.subscribe)
        }

        like.setOnClickListener {
            val current = item ?: return@setOnClickListener
            viewLifecycleOwner.lifecycleScope.launch {
                repo.videos.setLiked(current.id, !current.liked)
            }
        }

        descriptionBox.setOnClickListener {
            descriptionExpanded = !descriptionExpanded
            description.maxLines = if (descriptionExpanded) Int.MAX_VALUE else 2
            expand.setText(if (descriptionExpanded) R.string.show_less else R.string.show_more)
        }

        viewLifecycleOwner.lifecycleScope.launch { repo.history.add(WatchHistory(videoId)) }

        viewLifecycleOwner.lifecycleScope.launch {
            repo.videos.observeItem(videoId).collect { data ->
                data ?: return@collect
                item = data
                title.text = data.title
                meta.text = getString(
                    R.string.views_and_date,
                    data.viewCount.ifBlank { "0" },
                    data.uploadDate
                )
                channelName.text = data.channelName
                channelMeta.text = data.channelHandle
                MediaImages.load(avatar, data.channelAvatarPath)
                description.text = data.description.ifBlank { getString(R.string.no_description) }
                updateLikeButton(like, data)
                if (player == null) setupPlayer(data.filePath)
                if (!ambientApplied) {
                    ambientApplied = true
                    viewLifecycleOwner.lifecycleScope.launch {
                        val color = MediaImages.ambientColor(data.thumbnailPath)
                        glow.setGlowColor(color)
                        (activity as? MainActivity)?.setAmbient(color)
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repo.comments.observeForVideo(videoId).collect { comments ->
                commentsHeader.text = getString(R.string.comments_header, comments.size)
                commentsEmpty.isVisible = comments.isEmpty()
                commentsAdapter.submit(buildRows(comments))
            }
        }
    }

    private fun updateLikeButton(button: MaterialButton, data: VideoItem) {
        val accent = ContextCompat.getColor(requireContext(), R.color.yt_accent)
        val normal = ContextCompat.getColor(requireContext(), R.color.yt_text)
        button.text = likeLabel(data.likeCount)
        button.setIconResource(R.drawable.ic_like)
        button.iconTint = ColorStateList.valueOf(if (data.liked) accent else normal)
        button.setTextColor(if (data.liked) accent else normal)
    }

    private fun setupPlayer(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) {
            requireContext().toast(R.string.missing_video)
            return
        }
        val exoPlayer = ExoPlayer.Builder(requireContext()).build()
        playerView?.player = exoPlayer
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        player = exoPlayer
    }

    private fun buildRows(comments: List<Comment>): List<CommentRow> {
        val ids = comments.map { it.id }.toSet()
        val children = comments
            .filter { it.parentId != null && it.parentId in ids }
            .groupBy { it.parentId }
        val roots = comments
            .filter { it.parentId == null || it.parentId !in ids }
            .sortedBy { it.createdAt }

        val rows = mutableListOf<CommentRow>()
        fun walk(comment: Comment, depth: Int) {
            rows += CommentRow(comment, depth.coerceAtMost(3))
            children[comment.id]
                ?.sortedBy { it.createdAt }
                ?.forEach { walk(it, depth + 1) }
        }
        roots.forEach { walk(it, 0) }
        return rows
    }

    private fun confirmDeleteComment(comment: Comment) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.delete_comment_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch { repo.deleteCommentThread(comment) }
            }
            .show()
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroyView() {
        playerView?.player = null
        player?.release()
        player = null
        playerView = null
        super.onDestroyView()
    }
}
