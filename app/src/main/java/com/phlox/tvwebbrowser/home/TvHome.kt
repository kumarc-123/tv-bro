package com.phlox.tvwebbrowser.home

import android.view.KeyEvent
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.isVisible
import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.browser.HomePageLinks
import com.phlox.tvwebbrowser.data.HistoryRepository
import com.phlox.tvwebbrowser.singleton.FaviconsPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The home screen of the TV interface ([HomeScreen]) in its [view], over the built-in home page of the current tab:
 * its state, its focus and the number keys of the remote.
 */
class TvHome(
    private val view: ComposeView,
    private val scope: CoroutineScope,
    private val config: Config,
    private val links: HomePageLinks,
    private val history: HistoryRepository,
    private val progress: WatchProgress,
    private val actions: HomeActions,
    voiceSearch: Boolean
) {
    private var state by mutableStateOf(HomeState(voiceSearch = voiceSearch))
    private var focusRequest by mutableStateOf<HomeFocusRequest?>(null)
    /** What had the focus last. Not a state: it is read when the focus is requested */
    private var focused = HomeFocus.KEY_1
    private var contentSet = false

    val isShown: Boolean get() = view.isVisible

    init {
        view.isVisible = false
        progress.load()
        scope.launch {
            combine(links.links, progress.videos) { links, videos -> links to videos }.collect { (links, videos) ->
                val sites = HomeState.sitesOf(links)
                state = state.copy(
                    sites = sites,
                    canEditSites = config.homePageLinksMode == Config.HomePageLinksMode.BOOKMARKS,
                    videos = if (config.incognitoMode) emptyList() else videos.take(HomeState.MAX_VIDEOS).map {
                        HomeVideo(it, HomeState.siteOf(it.url, sites), progress.pictureFile(it))
                    }
                )
                //the item under the remote is gone (a video that is over, a deleted bookmark)
                if (view.hasFocus() && !canFocus(focused, state)) focus()
            }
        }
    }

    fun show() {
        if (isShown) return
        if (!contentSet) {
            contentSet = true
            view.setContent { HomeScreen(state, actions, focusRequest,
                loadLogo = { FaviconsPool.get(it)?.asImageBitmap() }) { focused = it } }
        }
        view.isVisible = true
        scope.launch {
            //the lists of the history are loaded with the tabs only
            if (config.homePageLinksMode != Config.HomePageLinksMode.BOOKMARKS) links.load()
            state = state.copy(
                canEditSites = config.homePageLinksMode == Config.HomePageLinksMode.BOOKMARKS,
                lastPage = history.lastPages(1).firstOrNull()?.url
            )
        }
    }

    /** The page [url] was asked for in place of the screen and has not started; null: the screen is what is shown */
    fun setOpening(url: String?) {
        val opening = url?.let { SiteNames.hostOf(it) ?: it }
        if (opening == state.opening) return
        state = state.copy(opening = opening)
        //the page did not come (it became a download, opened in an app): the items are there again
        if (opening == null && isShown && view.hasFocus()) focus()
    }

    fun hide() {
        view.isVisible = false
    }

    /** While the bar is open over the screen the remote stays in the bar */
    fun setCovered(covered: Boolean) {
        view.descendantFocusability =
            if (covered) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

    fun focus() {
        //the view gives the focus to its first item on the way
        val item = focused
        view.requestFocus()
        focusRequest = HomeFocusRequest(item)
    }

    /** The number keys, while the remote is on the screen; @return true if the key is one of them */
    fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!isShown || state.opening != null || !view.hasFocus() || !event.hasNoModifiers()) return false
        val digit = when (event.keyCode) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> event.keyCode - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> event.keyCode - KeyEvent.KEYCODE_NUMPAD_0
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            when (val key = state.key(digit)) {
                is HomeState.Key.Open -> actions.open(key.url)
                HomeState.Key.AddSite -> actions.addSite()
                null -> {}
            }
        }
        return true
    }
}
