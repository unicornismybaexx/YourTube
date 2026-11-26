package com.yourtube.local.ui

import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.data.VideoItem
import com.yourtube.local.ui.adapters.ChannelAdapter
import com.yourtube.local.ui.adapters.VideoAdapter
import com.yourtube.local.ui.dialogs.ChannelEditorSheet
import com.yourtube.local.ui.dialogs.VideoEditorSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class LibraryFragment : Fragment(R.layout.fragment_library) {

    private lateinit var list: RecyclerView
    private lateinit var empty: TextView
    private var job: Job? = null

    private val repo by lazy { YourTube.repo(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        (activity as? MainActivity)?.setAmbient(null)

        list = view.findViewById(R.id.libraryList)
        empty = view.findViewById(R.id.libraryEmpty)
        val tabs = view.findViewById<TabLayout>(R.id.libraryTabs)

        tabs.addTab(tabs.newTab().setText(R.string.tab_channels))
        tabs.addTab(tabs.newTab().setText(R.string.tab_videos))
        tabs.addTab(tabs.newTab().setText(R.string.tab_history))
        tabs.addTab(tabs.newTab().setText(R.string.tab_liked))

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = show(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = show(tab.position)
        })

        view.findViewById<ImageButton>(R.id.btnLibraryCreate).setOnClickListener {
            ChannelEditorSheet.create().show(childFragmentManager, "channel-editor")
        }

        show(0)
    }

    private fun show(index: Int) {
        job?.cancel()
        val main = activity as? MainActivity
        if (index == 0) {
            val adapter = ChannelAdapter { channelId -> main?.openChannel(channelId) }
            list.layoutManager = LinearLayoutManager(requireContext())
            list.adapter = adapter
            empty.text = getString(R.string.channels_empty)
            job = viewLifecycleOwner.lifecycleScope.launch {
                repo.channels.observeAll().collect { channels ->
                    adapter.submit(channels)
                    empty.isVisible = channels.isEmpty()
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
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        val source: Flow<List<VideoItem>> = when (index) {
            2 -> repo.videos.observeHistory()
            3 -> repo.videos.observeLiked()
            else -> repo.videos.observeAll()
        }
        empty.text = getString(
            when (index) {
                2 -> R.string.history_empty
                3 -> R.string.liked_empty
                else -> R.string.videos_empty
            }
        )
        job = viewLifecycleOwner.lifecycleScope.launch {
            source.collect { videos ->
                adapter.submit(videos)
                empty.isVisible = videos.isEmpty()
            }
        }
    }
}
