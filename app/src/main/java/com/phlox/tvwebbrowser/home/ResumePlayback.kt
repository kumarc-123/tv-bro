package com.phlox.tvwebbrowser.home

import kotlin.math.abs
import kotlin.math.max

/**
 * Carrying on with a video of the home screen: its page opens, and when the page has the same video (told by its
 * length: ads come first) it is moved to where the user left it, once. A site that remembers the place itself is left
 * alone. The page often waits for the user to press play, so this waits too, for [TIMEOUT_MS].
 */
class ResumePlayback(private val clock: () -> Long) {
    companion object {
        const val TIMEOUT_MS = 10 * 60 * 1000L
        /** The page is there already (or past it) */
        private const val CLOSE_SECONDS = 5.0
        private const val LENGTH_TOLERANCE_SECONDS = 2.0
        private const val LENGTH_TOLERANCE = 0.01
    }

    private var video: WatchedVideo? = null
    private var startedAt = 0L

    fun start(video: WatchedVideo) {
        this.video = video
        startedAt = clock()
    }

    /** The page [url] is about to go on with its video: its place is not to be recorded over meanwhile */
    fun waitsFor(url: String): Boolean = current()?.let { WatchList.pageKey(it.url) == WatchList.pageKey(url) } == true

    /**
     * The page [url] has media at [position]
     * @return where to move it, null to leave it where it is
     */
    fun onMedia(url: String, position: Double, duration: Double?): Double? {
        val video = current() ?: return null
        if (!waitsFor(url) || duration == null) return null
        if (abs(duration - video.duration) > max(LENGTH_TOLERANCE_SECONDS, video.duration * LENGTH_TOLERANCE)) {
            //an ad before the video; another long video took its place on the page
            if (duration >= WatchList.MIN_DURATION) this.video = null
            return null
        }
        this.video = null
        return if (position >= video.position - CLOSE_SECONDS) null else video.position
    }

    private fun current(): WatchedVideo? {
        if (video != null && clock() - startedAt > TIMEOUT_MS) video = null
        return video
    }
}
