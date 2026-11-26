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
import com.yourtube.local.data.Channel
import com.yourtube.local.ui.toast
import com.yourtube.local.util.MediaImages
import com.yourtube.local.util.normalizeHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChannelEditorSheet : GlassSheet() {

    companion object {
        private const val ARG_ID = "channelId"

        fun create(): ChannelEditorSheet = ChannelEditorSheet().apply {
            arguments = Bundle().apply { putLong(ARG_ID, 0L) }
        }

        fun edit(channelId: Long): ChannelEditorSheet = ChannelEditorSheet().apply {
            arguments = Bundle().apply { putLong(ARG_ID, channelId) }
        }
    }

    private val repo by lazy { YourTube.repo(requireContext()) }
    private var channelId = 0L
    private var existing: Channel? = null
    private var avatarPath: String? = null
    private var bannerPath: String? = null

    private lateinit var titleView: TextView
    private lateinit var nameInput: TextInputEditText
    private lateinit var handleInput: TextInputEditText
    private lateinit var subsInput: TextInputEditText
    private lateinit var bioInput: TextInputEditText
    private lateinit var avatarPreview: ShapeableImageView
    private lateinit var bannerPreview: ShapeableImageView
    private lateinit var deleteButton: View

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val path = repo.importFile(uri, "avatars", "avatar") ?: return@launch
            avatarPath?.let { repo.deleteFile(it) }
            avatarPath = path
            MediaImages.load(avatarPreview, path)
        }
    }

    private val pickBanner = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val path = repo.importFile(uri, "banners", "banner") ?: return@launch
            bannerPath?.let { repo.deleteFile(it) }
            bannerPath = path
            MediaImages.load(bannerPreview, path)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.sheet_channel_editor, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        channelId = requireArguments().getLong(ARG_ID)

        titleView = view.findViewById(R.id.channelEditorTitle)
        nameInput = view.findViewById(R.id.inputName)
        handleInput = view.findViewById(R.id.inputHandle)
        subsInput = view.findViewById(R.id.inputSubs)
        bioInput = view.findViewById(R.id.inputBio)
        avatarPreview = view.findViewById(R.id.avatarPreview)
        bannerPreview = view.findViewById(R.id.bannerPreview)
        deleteButton = view.findViewById(R.id.btnDeleteChannel)

        view.findViewById<View>(R.id.btnPickAvatar).setOnClickListener {
            pickAvatar.launch(arrayOf("image/*"))
        }
        view.findViewById<View>(R.id.btnPickBanner).setOnClickListener {
            pickBanner.launch(arrayOf("image/*"))
        }
        view.findViewById<View>(R.id.btnCancelChannel).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnSaveChannel).setOnClickListener { save() }
        deleteButton.setOnClickListener { confirmDelete() }

        if (channelId == 0L) {
            titleView.setText(R.string.new_channel)
            subsInput.setText("0")
        } else {
            loadChannel()
        }
    }

    private fun loadChannel() {
        viewLifecycleOwner.lifecycleScope.launch {
            val channel = withContext(Dispatchers.IO) { repo.channels.getById(channelId) } ?: return@launch
            existing = channel
            nameInput.setText(channel.name)
            handleInput.setText(channel.handle)
            subsInput.setText(channel.subscriberCount)
            bioInput.setText(channel.description)
            avatarPath = channel.avatarPath
            bannerPath = channel.bannerPath
            MediaImages.load(avatarPreview, channel.avatarPath)
            MediaImages.load(bannerPreview, channel.bannerPath)
            titleView.setText(R.string.edit_channel)
            deleteButton.isVisible = true
        }
    }

    private fun save() {
        val name = nameInput.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            requireContext().toast(R.string.channel_name_required)
            return
        }
        val handle = normalizeHandle(
            handleInput.text?.toString().orEmpty(),
            name.replace(" ", "").lowercase()
        )
        val subscribers = subsInput.text?.toString()?.trim().orEmpty().ifBlank { "0" }
        val bio = bioInput.text?.toString()?.trim().orEmpty()

        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val current = existing
                if (current == null) {
                    repo.channels.insert(
                        Channel(
                            name = name,
                            handle = handle,
                            subscriberCount = subscribers,
                            description = bio,
                            avatarPath = avatarPath,
                            bannerPath = bannerPath
                        )
                    )
                } else {
                    repo.channels.update(
                        current.copy(
                            name = name,
                            handle = handle,
                            subscriberCount = subscribers,
                            description = bio,
                            avatarPath = avatarPath,
                            bannerPath = bannerPath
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
            .setMessage(R.string.delete_channel_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteChannel(current.id)
                    dismissAllowingStateLoss()
                }
            }
            .show()
    }
}
