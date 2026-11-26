package com.yourtube.local.ui

import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.chip.Chip
import com.yourtube.local.R
import com.yourtube.local.ui.dialogs.CreateSheet
import com.yourtube.local.ui.widgets.AmbientBackgroundView

class MainActivity : AppCompatActivity() {

    companion object {
        const val TAB_HOME = 0
        const val TAB_SEARCH = 1
        const val TAB_YOU = 2

        const val FILTER_ALL = 0
        const val FILTER_SUBS = 1
        const val FILTER_RECENT = 2

        private const val KEY_TAB = "current_tab"
    }

    private lateinit var ambient: AmbientBackgroundView
    private lateinit var topBar: LinearLayout
    private lateinit var chipScroll: HorizontalScrollView
    private lateinit var bottomNav: View
    private lateinit var wordmark: TextView
    private lateinit var btnBack: ImageView
    private lateinit var btnSearchTop: ImageView
    private lateinit var btnCreate: View
    private lateinit var chipAll: Chip
    private lateinit var chipSubs: Chip
    private lateinit var chipRecent: Chip
    private lateinit var navHomeIcon: ImageView
    private lateinit var navHomeLabel: TextView
    private lateinit var navSearchIcon: ImageView
    private lateinit var navSearchLabel: TextView
    private lateinit var navYouIcon: ImageView
    private lateinit var navYouLabel: TextView

    private var currentTab = TAB_HOME
    var homeFilter = FILTER_ALL
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        bindViews()
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
        applyInsets()
        wireNavigation()

        supportFragmentManager.addOnBackStackChangedListener { updateChrome() }

        if (savedInstanceState == null) {
            openTab(TAB_HOME)
        } else {
            currentTab = savedInstanceState.getInt(KEY_TAB, TAB_HOME)
            applyFilterChips(homeFilter)
            highlightTab(currentTab)
            updateChrome()
        }
    }

    private fun bindViews() {
        ambient = findViewById(R.id.ambient)
        topBar = findViewById(R.id.topBar)
        chipScroll = findViewById(R.id.chipScroll)
        bottomNav = findViewById(R.id.bottomNav)
        wordmark = findViewById(R.id.wordmark)
        btnBack = findViewById(R.id.btnBack)
        btnSearchTop = findViewById(R.id.btnSearchTop)
        btnCreate = findViewById(R.id.btnCreate)
        chipAll = findViewById(R.id.chipAll)
        chipSubs = findViewById(R.id.chipSubs)
        chipRecent = findViewById(R.id.chipRecent)
        navHomeIcon = findViewById(R.id.navHomeIcon)
        navHomeLabel = findViewById(R.id.navHomeLabel)
        navSearchIcon = findViewById(R.id.navSearchIcon)
        navSearchLabel = findViewById(R.id.navSearchLabel)
        navYouIcon = findViewById(R.id.navYouIcon)
        navYouLabel = findViewById(R.id.navYouLabel)
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topBar.updatePadding(top = bars.top)
            val params = bottomNav.layoutParams as FrameLayout.LayoutParams
            params.bottomMargin = dp(12) + bars.bottom
            bottomNav.layoutParams = params
            insets
        }
    }

    private fun wireNavigation() {
        findViewById<View>(R.id.navHome).setOnClickListener { openTab(TAB_HOME) }
        findViewById<View>(R.id.navSearch).setOnClickListener { openTab(TAB_SEARCH) }
        findViewById<View>(R.id.navYou).setOnClickListener { openTab(TAB_YOU) }

        btnCreate.setOnClickListener { openCreateSheet() }
        btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        btnSearchTop.setOnClickListener { openTab(TAB_SEARCH, focusSearch = true) }

        chipAll.setOnClickListener { selectFilter(FILTER_ALL) }
        chipSubs.setOnClickListener { selectFilter(FILTER_SUBS) }
        chipRecent.setOnClickListener { selectFilter(FILTER_RECENT) }
    }

    private fun dp(value: Int): Int = (resources.displayMetrics.density * value).toInt()

    private fun openTab(tab: Int, focusSearch: Boolean = false) {
        currentTab = tab
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val fragment: Fragment = when (tab) {
            TAB_SEARCH -> SearchFragment.newInstance(focusSearch)
            TAB_YOU -> LibraryFragment()
            else -> HomeFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment, "tab-$tab")
            .commit()
        highlightTab(tab)
        updateChrome()
    }

    private fun selectFilter(filter: Int) {
        homeFilter = filter
        applyFilterChips(filter)
        (supportFragmentManager.findFragmentById(R.id.fragment_container) as? HomeFragment)?.setFilter(filter)
    }

    private fun applyFilterChips(filter: Int) {
        chipAll.isChecked = filter == FILTER_ALL
        chipSubs.isChecked = filter == FILTER_SUBS
        chipRecent.isChecked = filter == FILTER_RECENT
    }

    private fun highlightTab(tab: Int) {
        val selected = ContextCompat.getColor(this, R.color.yt_text)
        val unselected = ContextCompat.getColor(this, R.color.yt_text_secondary)

        navHomeIcon.setColorFilter(if (tab == TAB_HOME) selected else unselected)
        navHomeLabel.setTextColor(if (tab == TAB_HOME) selected else unselected)
        navSearchIcon.setColorFilter(if (tab == TAB_SEARCH) selected else unselected)
        navSearchLabel.setTextColor(if (tab == TAB_SEARCH) selected else unselected)
        navYouIcon.setColorFilter(if (tab == TAB_YOU) selected else unselected)
        navYouLabel.setTextColor(if (tab == TAB_YOU) selected else unselected)
    }

    private fun updateChrome() {
        val inDetail = supportFragmentManager.backStackEntryCount > 0
        btnBack.isVisible = inDetail
        wordmark.isVisible = true
        chipScroll.isVisible = !inDetail && currentTab == TAB_HOME
    }

    fun openWatch(videoId: Long) {
        pushDetail(WatchFragment.newInstance(videoId))
    }

    fun openChannel(channelId: Long) {
        pushDetail(ChannelFragment.newInstance(channelId))
    }

    private fun pushDetail(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack("detail")
            .commit()
    }

    fun openCreateSheet() {
        CreateSheet().show(supportFragmentManager, "create-sheet")
    }

    fun setAmbient(color: Int?) {
        ambient.setAmbientColor(color)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }
}
