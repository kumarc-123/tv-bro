package com.phlox.tvwebbrowser.home

import com.phlox.tvwebbrowser.webengine.MediaState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchRecorderTest {
    private var page: WatchRecorder.Page? = WatchRecorder.Page("https://kino.example/film", "Film")
    private val records = ArrayList<Pair<String, Int>>()
    private val seeks = ArrayList<Double>()

    private fun TestScope.recorder() = WatchRecorder(backgroundScope, { currentTime }, object : WatchRecorder.Host {
        override fun page() = page
        override fun record(page: WatchRecorder.Page, position: Double, duration: Double?) {
            records += page.url to position.toInt()
        }
        override fun seekTo(position: Double) { seeks += position }
    })

    private fun TestScope.media(position: Double = 100.0, playing: Boolean = true, muted: Boolean = false, live: Boolean = false) =
        MediaState(playing = playing, position = position, duration = if (live) null else 3600.0, fullscreen = false,
            muted = muted, at = currentTime, live = live)

    @Test
    fun aPlayingVideoIsRecordedNowAndThenAndWhenItStops() = runTest {
        val recorder = recorder()
        recorder.setMedia(media())
        advanceTimeBy(20_001)
        assertEquals(listOf(110, 120), records.map { it.second })
        advanceTimeBy(3_000)
        recorder.setMedia(media(123.0, playing = false))
        assertEquals(123, records.last().second)
        advanceTimeBy(60_000)
        assertEquals(3, records.size)
    }

    @Test
    fun aVideoIsRecordedForItsPageAlsoWhenAnotherOneIsShown() = runTest {
        val recorder = recorder()
        recorder.setMedia(media())
        page = WatchRecorder.Page("https://other.example/", "Other")
        recorder.setMedia(null)
        assertEquals(listOf("https://kino.example/film" to 100), records)
    }

    @Test
    fun mutedAndLiveVideosAndPagesWithoutARecordAreNot() = runTest {
        val recorder = recorder()
        recorder.setMedia(media(muted = true))
        recorder.setMedia(media(live = true))
        page = null
        recorder.setMedia(media())
        advanceTimeBy(30_000)
        recorder.setMedia(null)
        runCurrent()
        assertEquals(emptyList<Pair<String, Int>>(), records)
    }

    @Test
    fun carryingOnMovesTheVideoAndKeepsItsPlaceUntilThen() = runTest {
        val recorder = recorder()
        recorder.carryOn(WatchedVideo("https://kino.example/film", "Film", 600.0, 3600.0, 1))
        val ad = MediaState(playing = true, position = 0.0, duration = 20.0, fullscreen = false, at = currentTime)
        recorder.setMedia(ad)
        advanceTimeBy(15_000)
        assertEquals(emptyList<Pair<String, Int>>(), records)
        recorder.setMedia(media(0.0))
        assertEquals(listOf(600.0), seeks)
    }
}
