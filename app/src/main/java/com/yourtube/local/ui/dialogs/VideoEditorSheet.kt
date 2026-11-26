package com.yourtube.local.ui.dialogs

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.textfield.TextInputEditText
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.data.Channel
import com.yourtube.local.data.Video
import com.yourtube.local.ui.toast
import com.yourtube.local.util.MediaImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class VideoEditorSheet : GlassSheet() {

    companion object {
        private const val ARG_ID = "videoId"

        fun create(): VideoEditorSheet = VideoEditorSheet().apply {
            arguments = Bundle().apply { putLong(ARG_ID, 0L) }
        }

        fun edit(videoId: Long): VideoEditorSheet = VideoEditorSheet().apply {
            arguments = Bundle().apply { putLong(ARG_ID, videoId) }
        }
    }

    private val repo by lazy { YourTube.repo(requireContext()) }
    private var videoId = 0L
    private var existing: Video? = null
    private var channels: List<Channel> = emptyList()
    private var selectedChannelId = 0L
    private var pickedUri: Uri? = null
    private var thumbnailPath: String? = null

    private lateinit var titleView: TextView
    private lateinit var fileLabel: TextView
    private lateinit var thumbnailPreview: ShapeableImageView
    private lateinit var channelInput: AutoCompleteTextView
    private lateinit var titleInput: TextInputEditText
    private lateinit var descInput: TextInputEditText
    private lateinit var viewsInput: TextInputEditText
    private lateinit var dateInput: TextInputEditText
    private lateinit var likesInput: TextInputEditText
    private lateinit var deleteButton: View

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        pickedUri = uri
        fileLabel.text = repo.displayName(uri)
    }

    private val pickThumbnail = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val path = repo.importFile(uri, "thumbnails", "thumb") ?: return@launch
            thumbnailPath?.let { repo.deleteFile(it) }
            thumbnailPath = path
            MediaImages.load(thumbnailPreview, path)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.sheet_video_editor, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        videoId = requireArguments().getLong(ARG_ID)

        titleView = view.findViewById(R.id.videoEditorTitle)
        fileLabel = view.findViewById(R.id.tvVideoFile)
        thumbnailPreview = view.findViewById(R.id.thumbnailPreview)
        channelInput = view.findViewById(R.id.inputChannel)
        titleInput = view.findViewById(R.id.inputTitle)
        descInput = view.findViewById(R.id.inputDesc)
        viewsInput = view.findViewById(R.id.inputViews)
        dateInput = view.findViewById(R.id.inputDate)
        likesInput = view.findViewById(R.id.inputLikes)
        deleteButton = view.findViewById(R.id.btnDeleteVideo)

        viewsInput.setText("0")
        dateInput.setText("Just now")
        likesInput.setText("0")

        view.findViewById<View>(R.id.btnPickVideo).setOnClickListener {
            pickVideo.launch(arrayOf("video/*"))
        }
        view.findViewById<View>(R.id.btnPickThumbnail).setOnClickListener {
            pickThumbnail.launch(arrayOf("image/*"))
        }
        view.findViewById<View>(R.id.btnCancelVideo).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnSaveVideo).setOnClickListener { save() }
        deleteButton.setOnClickListener { confirmDelete() }

        if (videoId == 0L) titleView.setText(R.string.new_video) else titleView.setText(R.string.edit_video_title)
        load()
    }

    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            if (videoId != 0L) {
                val video = withContext(Dispatchers.IO) { repo.videos.get(videoId) }
                if (video != null) {
                    existing = video
                    selectedChannelId = video.channelId
                    titleInput.setText(video.title)
                    descInput.setText(video.description)
                    viewsInput.setText(video.viewCount)
                    dateInput.setText(video.uploadDate)
                    likesInput.setText(video.likeCount)
                    thumbnailPath = video.thumbnailPath
                    MediaImages.load(thumbnailPreview, video.thumbnailPath)
                    fileLabel.text = File(video.filePath).name
                    deleteButton.isVisible = true
                }
            }

            channels = withContext(Dispatchers.IO) { repo.channels.getAll() }
            if (channels.isEmpty()) {
                requireContext().toast(R.string.create_channel_first)
                dismissAllowingStateLoss()
                return@launch
            }
            if (selectedChannelId == 0L) selectedChannelId = channels.first().id

            channelInput.setAdapter(
                ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_list_item_1,
                    channels.map { it.name }
                )
            )
            channels.firstOrNull { it.id == selectedChannelId }
                ?.let { channelInput.setText(it.name, false) }
            channelInput.setOnItemClickListener { _, _, position, _ ->
                channels.getOrNull(position)?.let { channel ->
                    selectedChannelId = channel.id
                    channelInput.setText(channel.name, false)
                }
            }
            channelInput.setOnClickListener { channelInput.showDropDown() }
        }
    }

    private fun save() {
        val current = existing
        val title = titleInput.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            requireContext().toast(R.string.title_required)
            return
        }
        if (selectedChannelId == 0L) {
            requireContext().toast(R.string.channel_required)
            return
        }
        if (current == null && pickedUri == null) {
            requireContext().toast(R.string.video_required)
            return
        }

        val description = descInput.text?.toString()?.trim().orEmpty()
        val views = viewsInput.text?.toString()?.trim().orEmpty().ifBlank { "0" }
        val date = dateInput.text?.toString()?.trim().orEmpty().ifBlank { "Just now" }
        val likes = likesInput.text?.toString()?.trim().orEmpty().ifBlank { "0" }
        val uri = pickedUri
        val thumbnail = thumbnailPath

        viewLifecycleOwner.lifecycleScope.launch {
            val imported = if (uri != null) repo.importFile(uri, "videos", "video") else null
            if (uri != null && imported == null) {
                requireContext().toast(R.string.video_unreadable)
                return@launch
            }
            val duration = if (imported != null) {
                repo.durationOfFile(imported)
            } else {
                current?.durationMs ?: 0L
            }

            withContext(Dispatchers.IO) {
                if (current == null) {
                    repo.videos.insert(
                        Video(
                            channelId = selectedChannelId,
                            title = title,
                            description = description,
                            filePath = imported!!,
                            thumbnailPath = thumbnail,
                            viewCount = views,
                            uploadDate = date,
                            likeCount = likes,
                            durationMs = duration
                        )
                    )
                } else {
                    if (imported != null) repo.deleteFile(current.filePath)
                    repo.videos.update(
                        current.copy(
                            channelId = selectedChannelId,
                            title = title,
                            description = description,
                            filePath = imported ?: current.filePath,
                            thumbnailPath = thumbnail,
                            viewCount = views,
                            uploadDate = date,
                            likeCount = likes,
                            durationMs = duration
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
            .setMessage(R.string.delete_video_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteVideo(current)
                    dismissAllowingStateLoss()
                }
            }
            .show()
    }
}
