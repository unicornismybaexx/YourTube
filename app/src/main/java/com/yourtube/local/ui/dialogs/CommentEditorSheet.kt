package com.yourtube.local.ui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.textfield.TextInputEditText
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.data.Comment
import com.yourtube.local.ui.toast
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.normalizeHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CommentEditorSheet : GlassSheet() {

    companion object {
        private const val ARG_VIDEO = "videoId"
        private const val ARG_COMMENT = "commentId"
        private const val ARG_PARENT = "parentId"

        fun create(videoId: Long): CommentEditorSheet = CommentEditorSheet().apply {
            arguments = Bundle().apply {
                putLong(ARG_VIDEO, videoId)
                putLong(ARG_COMMENT, 0L)
                putLong(ARG_PARENT, 0L)
            }
        }

        fun reply(videoId: Long, parentId: Long): CommentEditorSheet = CommentEditorSheet().apply {
            arguments = Bundle().apply {
                putLong(ARG_VIDEO, videoId)
                putLong(ARG_COMMENT, 0L)
                putLong(ARG_PARENT, parentId)
            }
        }

        fun edit(comment: Comment): CommentEditorSheet = CommentEditorSheet().apply {
            arguments = Bundle().apply {
                putLong(ARG_VIDEO, comment.videoId)
                putLong(ARG_COMMENT, comment.id)
                putLong(ARG_PARENT, comment.parentId ?: 0L)
            }
        }
    }

    private val repo by lazy { YourTube.repo(requireContext()) }
    private var videoId = 0L
    private var commentId = 0L
    private var parentId = 0L
    private var existing: Comment? = null
    private var avatarPath: String? = null

    private lateinit var titleView: TextView
    private lateinit var avatarPreview: ShapeableImageView
    private lateinit var nameInput: TextInputEditText
    private lateinit var handleInput: TextInputEditText
    private lateinit var textInput: TextInputEditText
    private lateinit var timeInput: TextInputEditText
    private lateinit var likesInput: TextInputEditText
    private lateinit var deleteButton: View

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val path = repo.importFile(uri, "avatars", "commenter") ?: return@launch
            avatarPath?.let { repo.deleteFile(it) }
            avatarPath = path
            MediaImages.load(avatarPreview, path)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.sheet_comment_editor, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        videoId = requireArguments().getLong(ARG_VIDEO)
        commentId = requireArguments().getLong(ARG_COMMENT)
        parentId = requireArguments().getLong(ARG_PARENT)

        titleView = view.findViewById(R.id.commentEditorTitle)
        avatarPreview = view.findViewById(R.id.commentAvatarPreview)
        nameInput = view.findViewById(R.id.inputCommentName)
        handleInput = view.findViewById(R.id.inputCommentHandle)
        textInput = view.findViewById(R.id.inputCommentText)
        timeInput = view.findViewById(R.id.inputCommentTime)
        likesInput = view.findViewById(R.id.inputCommentLikes)
        deleteButton = view.findViewById(R.id.btnDeleteComment)

        timeInput.setText(getString(R.string.now))
        likesInput.setText("0")

        view.findViewById<View>(R.id.btnPickCommentAvatar).setOnClickListener {
            pickAvatar.launch(arrayOf("image/*"))
        }
        view.findViewById<View>(R.id.btnCancelComment).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnSaveComment).setOnClickListener { save() }
        deleteButton.setOnClickListener { confirmDelete() }

        if (commentId == 0L) {
            titleView.setText(if (parentId != 0L) R.string.reply else R.string.add_comment_title)
        } else {
            loadComment()
        }
    }

    private fun loadComment() {
        viewLifecycleOwner.lifecycleScope.launch {
            val comment = withContext(Dispatchers.IO) { repo.comments.get(commentId) } ?: return@launch
            existing = comment
            nameInput.setText(comment.authorName)
            handleInput.setText(comment.authorHandle)
            textInput.setText(comment.text)
            timeInput.setText(comment.timestamp)
            likesInput.setText(comment.likeCount)
            avatarPath = comment.avatarPath
            MediaImages.load(avatarPreview, comment.avatarPath)
            titleView.setText(R.string.edit_comment_title)
            deleteButton.isVisible = true
        }
    }

    private fun save() {
        val text = textInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            requireContext().toast(R.string.comment_text_required)
            return
        }
        val name = nameInput.text?.toString()?.trim().orEmpty().ifBlank { "You" }
        val handle = normalizeHandle(handleInput.text?.toString().orEmpty(), "you")
        val timestamp = timeInput.text?.toString()?.trim().orEmpty().ifBlank { getString(R.string.now) }
        val likes = likesInput.text?.toString()?.trim().orEmpty().ifBlank { "0" }

        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val current = existing
                if (current == null) {
                    repo.comments.insert(
                        Comment(
                            videoId = videoId,
                            parentId = parentId.takeIf { it != 0L },
                            authorName = name,
                            authorHandle = handle,
                            avatarPath = avatarPath,
                            text = text,
                            timestamp = timestamp,
                            likeCount = likes
                        )
                    )
                } else {
                    repo.comments.update(
                        current.copy(
                            authorName = name,
                            authorHandle = handle,
                            avatarPath = avatarPath,
                            text = text,
                            timestamp = timestamp,
                            likeCount = likes
                        )
                    )
                }
            }
            dismissAllowingStateLoss()
        }
    }

    private fun confirmDelete() {
        val current = existing ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.delete_comment_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteCommentThread(current)
                    dismissAllowingStateLoss()
                }
            }
            .show()
    }
}
