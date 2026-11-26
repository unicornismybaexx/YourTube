package com.yourtube.local.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourtube.local.R
import com.yourtube.local.YourTube
import com.yourtube.local.ui.adapters.VideoAdapter
import com.yourtube.local.ui.dialogs.VideoEditorSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SearchFragment : Fragment(R.layout.fragment_search) {

    companion object {
        private const val ARG_FOCUS = "focus"

        fun newInstance(focusInput: Boolean = false): SearchFragment =
            SearchFragment().apply { arguments = Bundle().apply { putBoolean(ARG_FOCUS, focusInput) } }
    }

    private val repo by lazy { YourTube.repo(requireContext()) }
    private var searchJob: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        (activity as? MainActivity)?.setAmbient(null)

        val input = view.findViewById<EditText>(R.id.searchInput)
        val results = view.findViewById<RecyclerView>(R.id.searchResults)
        val emptyView = view.findViewById<TextView>(R.id.searchEmpty)
        val prompt = view.findViewById<TextView>(R.id.searchPrompt)

        val adapter = VideoAdapter(
            onOpen = { videoId -> (activity as? MainActivity)?.openWatch(videoId) },
            onChannel = { channelId -> (activity as? MainActivity)?.openChannel(channelId) },
            onMore = { videoId ->
                VideoEditorSheet.edit(videoId).show(childFragmentManager, "video-editor")
            }
        )
        results.layoutManager = LinearLayoutManager(requireContext())
        results.adapter = adapter

        input.doAfterTextChanged { editable ->
            val query = editable?.toString()?.trim().orEmpty()
            searchJob?.cancel()
            if (query.isEmpty()) {
                adapter.submit(emptyList())
                results.isVisible = false
                prompt.isVisible = true
                emptyView.isVisible = false
                return@doAfterTextChanged
            }
            prompt.isVisible = false
            results.isVisible = true
            searchJob = viewLifecycleOwner.lifecycleScope.launch {
                repo.videos.search(query).collect { items ->
                    adapter.submit(items)
                    emptyView.text = getString(R.string.search_empty, query)
                    emptyView.isVisible = items.isEmpty()
                    results.isVisible = items.isNotEmpty()
                }
            }
        }

        if (requireArguments().getBoolean(ARG_FOCUS)) {
            input.requestFocus()
            input.post {
                val manager =
                    requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                manager?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }
}
