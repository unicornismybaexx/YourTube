package com.yourtube.local.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.data.Channel
import com.yourtube.local.ui.dialogs.ChannelEditorSheet
import com.yourtube.local.ui.dialogs.VideoEditorSheet
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.subscriberLabel
import kotlinx.coroutines.launch

class ChannelFragment : Fragment(R.layout.fragment_channel) {

    companion object {
        private const val ARG_ID = "channelId"

        fun newInstance(channelId: Long): ChannelFragment =
            ChannelFragment().apply { arguments = Bundle().apply { putLong(ARG_ID, channelId) } }
    }

    private var channelId = 0L
    private var channel: Channel? = null
    private val repo by lazy { YourTube.repo(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        channelId = requireArguments().getLong(ARG_ID)

        val banner = view.findViewById<ShapeableImageView>(R.id.channelBanner)
        val avatar = view.findViewById<ShapeableImageView>(R.id.channelAvatar)
        val name = view.findViewById<TextView>(R.id.channelName)
        val meta = view.findViewById<TextView>(R.id.channelMeta)
        val description = view.findViewById<TextView>(R.id.channelDescription)
        val videoCount = view.findViewById<TextView>(R.id.channelVideoCount)
        val container = view.findViewById<LinearLayout>(R.id.channelVideos)
        val empty = view.findViewById<TextView>(R.id.channelEmpty)

        view.findViewById<MaterialButton>(R.id.btnEditChannel).setOnClickListener {
            ChannelEditorSheet.edit(channelId).show(childFragmentManager, "channel-editor")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repo.channels.observeById(channelId).collect { data ->
                data ?: return@collect
                channel = data
                name.text = data.name
                meta.text = "${data.handle} • ${subscriberLabel(data.subscriberCount)}"
                description.text = data.description.ifBlank { getString(R.string.no_description) }
                MediaImages.load(avatar, data.avatarPath)
                MediaImages.load(banner, data.bannerPath)
                (activity as? MainActivity)?.setAmbient(
                    MediaImages.ambientColor(data.bannerPath ?: data.avatarPath)
                )
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repo.videos.observeByChannel(channelId).collect { videos ->
                container.removeAllViews()
                videoCount.text = "${getString(R.string.videos_section)} • ${videos.size}"
                empty.isVisible = videos.isEmpty()
                videos.forEach { item ->
                    val card = layoutInflater.inflate(R.layout.item_video_card, container, false)
                    VideoCards.bind(
                        card,
                        item,
                        onOpen = { videoId -> (activity as? MainActivity)?.openWatch(videoId) },
                        onChannel = { id -> (activity as? MainActivity)?.openChannel(id) },
                        onMore = { videoId ->
                            VideoEditorSheet.edit(videoId).show(childFragmentManager, "video-editor")
                        }
                    )
                    container.addView(card)
                }
            }
        }
    }
}
