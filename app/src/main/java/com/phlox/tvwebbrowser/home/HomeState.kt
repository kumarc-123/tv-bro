package com.phlox.tvwebbrowser.home

import androidx.compose.runtime.Immutable
import com.phlox.tvwebbrowser.model.HomePageLink
import java.io.File

/** A site on a key of the home screen; [place] is its place among the links of the home page */
@Immutable
data class HomeSite(val name: String, val url: String, val place: Int)

/** An unfinished video as the home screen shows it */
@Immutable
data class HomeVideo(val video: WatchedVideo, val site: String, val picture: File?)

/**
 * What the TV home screen shows.
 *
 * @param sites those of the keys 1 to 9, at most [MAX_SITES]
 * @param canEditSites the sites are bookmarks the user can add and change (not the pages of the history)
 * @param lastPage the page of the key 0, null when nothing was visited
 */
@Immutable
data class HomeState(
    val sites: List<HomeSite> = emptyList(),
    val canEditSites: Boolean = false,
    val videos: List<HomeVideo> = emptyList(),
    val lastPage: String? = null,
    val voiceSearch: Boolean = false,
    /** The site of the page that takes the place of the screen as soon as it starts */
    val opening: String? = null
) {
    /** What a number key of the remote does */
    sealed interface Key {
        class Open(val url: String) : Key
        data object AddSite : Key
    }

    /** @return null when the key does nothing */
    fun key(digit: Int): Key? = when {
        digit == 0 -> lastPage?.let { Key.Open(it) }
        digit in 1..sites.size -> Key.Open(sites[digit - 1].url)
        digit == addSiteDigit -> Key.AddSite
        else -> null
    }

    /** The first free key, null when there is none or the sites are not the user's bookmarks */
    val addSiteDigit: Int? get() = if (canEditSites && sites.size < MAX_SITES) sites.size + 1 else null

    companion object {
        const val MAX_SITES = 9
        /** One big, one small under it */
        const val MAX_VIDEOS = 2

        fun sitesOf(links: List<HomePageLink>): List<HomeSite> = links.filter { it.url.isNotBlank() }.take(MAX_SITES)
            .mapIndexed { i, link ->
                HomeSite(SiteNames.nameOf(link.title, link.url), link.dest_url?.ifBlank { null } ?: link.url, link.order ?: i)
            }

        /** The name of the site of a video: that of its key, else its host */
        fun siteOf(url: String, sites: List<HomeSite>): String {
            val host = SiteNames.hostOf(url) ?: return url
            return sites.firstOrNull { SiteNames.hostOf(it.url) == host }?.name ?: host
        }
    }
}
