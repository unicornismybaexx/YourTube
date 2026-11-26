package com.yourtube.local.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.ui.adapters.ChannelAdapter
import com.yourtube.local.ui.adapters.VideoAdapter
import com.yourtube.local.ui.dialogs.VideoEditorSheet
import com.yourtube.local.util.MediaImages
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {

    private lateinit var recycler: RecyclerView
    private lateinit var refresh: SwipeRefreshLayout
    private lateinit var empty: TextView
    private var collectJob: Job? = null
    private var filter = MainActivity.FILTER_ALL

    private val repo by lazy { YourTube.repo(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        recycler = view.findViewById(R.id.homeList)
        refresh = view.findViewById(R.id.refresh)
        empty = view.findViewById(R.id.homeEmpty)

        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.yt_accent))
        refresh.setOnRefreshListener {
            MediaImages.clearCache()
            bind()
        }

        filter = (activity as? MainActivity)?.homeFilter ?: MainActivity.FILTER_ALL
        bind()
    }

    fun setFilter(newFilter: Int) {
        filter = newFilter
        if (!isAdded || view == null) return
        bind()
    }

    private fun bind() {
        if (!isAdded || view == null) return
        collectJob?.cancel()
        refresh.isRefreshing = false
        val main = activity as? MainActivity

        if (filter == MainActivity.FILTER_SUBS) {
            val adapter = ChannelAdapter { channelId -> main?.openChannel(channelId) }
            recycler.layoutManager = GridLayoutManager(requireContext(), 2)
            recycler.adapter = adapter
            empty.text = getString(R.string.channels_empty)
            collectJob = viewLifecycleOwner.lifecycleScope.launch {
                repo.channels.observeAll().collect { channels ->
                    adapter.submit(channels)
                    empty.isVisible = channels.isEmpty()
                    refresh.isRefreshing = false
                    if (channels.isEmpty()) main?.setAmbient(null)
                }
            }
            return
        }

        val adapter = VideoAdapter(
            onOpen = { videoId -> main?.openWatch(videoId) },
            onChannel = { channelId -> main?.openChannel(channelId) },
            onMore = { videoId ->
                VideoEditorSheet.edit(videoId).show(childFragmentManager, "video-editor")
            }
        )
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        empty.text = getString(R.string.home_empty)

        collectJob = viewLifecycleOwner.lifecycleScope.launch {
            repo.videos.observeAll().collect { videos ->
                // Home shuffles the local library on launch and on every refresh, like a feed.
                val data = if (filter == MainActivity.FILTER_ALL) videos.shuffled() else videos
                adapter.submit(data)
                empty.isVisible = data.isEmpty()
                refresh.isRefreshing = false
                if (data.isEmpty()) {
                    main?.setAmbient(null)
                } else {
                    main?.setAmbient(MediaImages.ambientColor(data.first().thumbnailPath))
                }
            }
        }
    }
}
