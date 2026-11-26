package com.yourtube.local.ui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CreateSheet : GlassSheet() {

    private val repo by lazy { YourTube.repo(requireContext()) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.sheet_create, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.rowCreateChannel).setOnClickListener {
            ChannelEditorSheet.create().show(parentFragmentManager, "channel-editor")
            dismissAllowingStateLoss()
        }

        view.findViewById<View>(R.id.rowUploadVideo).setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val hasChannels = withContext(Dispatchers.IO) { repo.channels.count() > 0 }
                if (hasChannels) {
                    VideoEditorSheet.create().show(parentFragmentManager, "video-editor")
                } else {
                    requireContext().toast(R.string.create_channel_first)
                }
                dismissAllowingStateLoss()
            }
        }
    }
}
