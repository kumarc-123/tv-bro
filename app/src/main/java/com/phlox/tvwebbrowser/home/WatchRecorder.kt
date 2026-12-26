package com.phlox.tvwebbrowser.home

import com.phlox.tvwebbrowser.webengine.MediaState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Follows the video the shown page plays (in the page or in the built-in player) and records where it is: every
 * [INTERVAL_MS] and when it stops. Moves the video of a page the home screen carries on with ([ResumePlayback]).
 */
class WatchRecorder(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val host: Host
) {
    companion object {
        const val INTERVAL_MS = 10_000L
    }

    class Page(val url: String, val title: String)

    interface Host {
        /** The page shown; null while another one loads in its place, and in the incognito mode */
        fun page(): Page?
        fun record(page: Page, position: Double, duration: Double?)
        /** Moves the video of the page, in seconds */
        fun seekTo(position: Double)
    }

    private val resume = ResumePlayback(clock)
    private var job: Job? = null
    /** What plays, with the page it was reported for: the page shown may be another one by the time it stops */
    private var playing: Pair<Page, MediaState>? = null

    fun carryOn(video: WatchedVideo) = resume.start(video)

    /** The media the page plays or, while it is open with the video of the page, the built-in player */
    fun setMedia(media: MediaState?) {
        val page = if (media == null) null else host.page()
        if (media != null && page != null && !media.live) {
            resume.onMedia(page.url, media.positionAt(clock()), media.duration)?.let { host.seekTo(it) }
        }
        val before = playing
        //muted videos are previews and ads
        playing = if (media != null && page != null && media.playing && !media.muted && !media.live) page to media else null
        if (playing == null) {
            job?.cancel()
            job = null
            before?.let { record(it) }
        } else if (job == null) {
            job = scope.launch {
                while (isActive) {
                    delay(INTERVAL_MS)
                    playing?.let { record(it) }
                }
            }
        }
    }

    private fun record(playing: Pair<Page, MediaState>) {
        val (page, media) = playing
        if (resume.waitsFor(page.url)) return
        host.record(page, media.positionAt(clock()), media.duration)
    }
}
