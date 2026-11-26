package com.yourtube.local.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.yourtube.local.R
import com.yourtube.local.data.Comment
import com.yourtube.local.ui.dp
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.likeLabel

data class CommentRow(
    val comment: Comment,
    val depth: Int
)

class CommentAdapter(
    private val onLike: (Comment) -> Unit,
    private val onReply: (Comment) -> Unit,
    private val onEdit: (Comment) -> Unit,
    private val onDelete: (Comment) -> Unit
) : RecyclerView.Adapter<CommentAdapter.Holder>() {

    private val rows = mutableListOf<CommentRow>()

    fun submit(list: List<CommentRow>) {
        rows.clear()
        rows.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_comment, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(rows[position])
    }

    inner class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val root: View = itemView.findViewById(R.id.commentRoot)
        private val avatar: ShapeableImageView = itemView.findViewById(R.id.commentAvatar)
        private val author: TextView = itemView.findViewById(R.id.commentAuthor)
        private val time: TextView = itemView.findViewById(R.id.commentTime)
        private val text: TextView = itemView.findViewById(R.id.commentText)
        private val like: TextView = itemView.findViewById(R.id.btnCommentLike)
        private val reply: TextView = itemView.findViewById(R.id.btnCommentReply)
        private val more: View = itemView.findViewById(R.id.btnCommentMore)

        fun bind(row: CommentRow) {
            val comment = row.comment
            val context = itemView.context
            root.setPadding(
                root.dp(12) + root.dp(22) * row.depth,
                root.paddingTop,
                root.paddingEnd,
                root.paddingBottom
            )

            author.text = comment.authorName
            time.text = "${comment.authorHandle} • ${comment.timestamp}"
            text.text = comment.text
            MediaImages.load(avatar, comment.avatarPath)

            val accent = ContextCompat.getColor(context, R.color.yt_accent)
            val muted = ContextCompat.getColor(context, R.color.yt_text_secondary)
            like.text = if (comment.liked) "♥ ${likeLabel(comment.likeCount)}" else "♡ ${likeLabel(comment.likeCount)}"
            like.setTextColor(if (comment.liked) accent else muted)

            like.setOnClickListener { onLike(comment) }
            reply.setOnClickListener { onReply(comment) }
            more.setOnClickListener { onEdit(comment) }
            itemView.setOnLongClickListener {
                onDelete(comment)
                true
            }
        }
    }
}
