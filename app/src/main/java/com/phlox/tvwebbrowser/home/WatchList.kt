package com.phlox.tvwebbrowser.home

/**
 * A video the user left before its end: the home screen offers to carry on with it.
 *
 * @param url the page it is on
 * @param position where the user left it, seconds
 * @param duration seconds
 * @param updated when it was watched last, milliseconds since the epoch
 * @param picture the file of the picture of its page, null while there is none
 */
data class WatchedVideo(
    val url: String,
    val title: String,
    val position: Double,
    val duration: Double,
    val updated: Long,
    val picture: String? = null
) {
    val progress: Float get() = (position / duration).toFloat().coerceIn(0f, 1f)
}

/** The rules of the list of unfinished videos (no storage), the latest first; one video for each page */
object WatchList {
    const val MAX_VIDEOS = 12
    /** Shorter videos are ads, previews and clips: nothing to carry on with */
    const val MIN_DURATION = 180.0
    /** A video left sooner than this was only looked at */
    const val MIN_POSITION = 30.0
    /** Only the credits are left */
    private const val END_FRACTION = 0.95
    private const val END_SECONDS = 30.0

    /**
     * What tells pages apart: the address without its fragment, unless the page is an application that keeps its
     * route there (`#/watch/1`, `#!watch/1`)
     */
    fun pageKey(url: String): String {
        val hash = url.indexOf('#')
        if (hash == -1) return url
        val route = url.startsWith("#/", hash) || url.startsWith("#!", hash)
        return if (route) url else url.substring(0, hash)
    }

    fun find(videos: List<WatchedVideo>, url: String): WatchedVideo? {
        val key = pageKey(url)
        return videos.firstOrNull { pageKey(it.url) == key }
    }

    /**
     * The video of the page [url] is at [position]: it goes to the top of the list, or leaves it when it is over.
     * Short videos, streams without an end ([duration] null) and videos only looked at change nothing.
     */
    fun record(
        videos: List<WatchedVideo>, url: String, title: String, position: Double, duration: Double?, now: Long
    ): List<WatchedVideo> {
        if (duration == null || !duration.isFinite() || !position.isFinite() || duration < MIN_DURATION) return videos
        val known = find(videos, url)
        val others = if (known == null) videos else videos - known
        if (position >= duration * END_FRACTION || duration - position <= END_SECONDS) return others
        if (position < MIN_POSITION) return videos
        val video = WatchedVideo(url, title.ifBlank { known?.title.orEmpty() }, position, duration, now, known?.picture)
        return (listOf(video) + others).take(MAX_VIDEOS)
    }

    fun forget(videos: List<WatchedVideo>, urls: Collection<String>): List<WatchedVideo> {
        val keys = urls.mapTo(HashSet()) { pageKey(it) }
        return videos.filter { pageKey(it.url) !in keys }
    }

    fun forgetBefore(videos: List<WatchedVideo>, time: Long): List<WatchedVideo> = videos.filter { it.updated >= time }
}
