package com.yourtube.local.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.yourtube.local.R
import com.yourtube.local.data.Channel
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.subscriberLabel

class ChannelAdapter(
    private val onOpen: (Long) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.Holder>() {

    private val items = mutableListOf<Channel>()

    fun submit(list: List<Channel>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_channel_card, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val avatar: ShapeableImageView = itemView.findViewById(R.id.channelCardAvatar)
        private val name: TextView = itemView.findViewById(R.id.channelCardName)
        private val meta: TextView = itemView.findViewById(R.id.channelCardMeta)

        fun bind(channel: Channel) {
            name.text = channel.name
            meta.text = "${channel.handle} • ${subscriberLabel(channel.subscriberCount)}"
            MediaImages.load(avatar, channel.avatarPath)
            itemView.setOnClickListener { onOpen(channel.id) }
        }
    }
}
