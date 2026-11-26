package com.yourtube.local.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yourtube.local.R
import com.yourtube.local.data.VideoItem
import com.yourtube.local.ui.VideoCards

class VideoAdapter(
    private val onOpen: (Long) -> Unit,
    private val onChannel: (Long) -> Unit,
    private val onMore: (Long) -> Unit = {}
) : RecyclerView.Adapter<VideoAdapter.Holder>() {

    private val items = mutableListOf<VideoItem>()

    fun submit(list: List<VideoItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_video_card, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        fun bind(item: VideoItem) {
            VideoCards.bind(itemView, item, onOpen, onChannel, onMore)
        }
    }
}
