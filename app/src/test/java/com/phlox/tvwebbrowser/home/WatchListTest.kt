package com.phlox.tvwebbrowser.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WatchListTest {
    private val film = "https://kino.example/film"
    private val other = "https://kino.example/other"

    private fun List<WatchedVideo>.record(url: String = film, position: Double = 600.0, duration: Double? = 3600.0,
                                          title: String = "Film", now: Long = 1) =
        WatchList.record(this, url, title, position, duration, now)

    @Test
    fun theLatestVideoIsFirstAndAPageHasOne() {
        val videos = emptyList<WatchedVideo>().record(now = 1).record(other, now = 2).record(position = 900.0, now = 3)
        assertEquals(listOf(film, other), videos.map { it.url })
        assertEquals(900.0, videos.first().position, 0.0)
    }

    @Test
    fun aVideoThatIsOverLeavesTheList() {
        val videos = emptyList<WatchedVideo>().record()
        assertEquals(emptyList<WatchedVideo>(), videos.record(position = 3500.0))
        //of a short one the last seconds, not only the last part
        assertEquals(emptyList<WatchedVideo>(), videos.record(position = 175.0, duration = 200.0))
    }

    @Test
    fun adsLiveStreamsAndVideosOnlyLookedAtChangeNothing() {
        val videos = emptyList<WatchedVideo>().record()
        assertEquals(videos, videos.record(position = 60.0, duration = 90.0))
        assertEquals(videos, videos.record(duration = null))
        assertEquals(videos, videos.record(duration = Double.NaN))
        assertEquals(videos, videos.record(other, position = 10.0))
    }

    @Test
    fun theListIsLimited() {
        var videos = emptyList<WatchedVideo>()
        repeat(WatchList.MAX_VIDEOS + 3) { videos = videos.record("https://kino.example/$it", now = it.toLong()) }
        assertEquals(WatchList.MAX_VIDEOS, videos.size)
        assertNull(WatchList.find(videos, "https://kino.example/0"))
    }

    @Test
    fun thePictureAndTheTitleStayWithTheVideo() {
        val videos = emptyList<WatchedVideo>().record().map { it.copy(picture = "a.webp") }.record(title = "", position = 700.0)
        assertEquals("a.webp", videos.single().picture)
        assertEquals("Film", videos.single().title)
    }

    @Test
    fun aFragmentIsAnotherPageOnlyWhenItIsARoute() {
        val videos = emptyList<WatchedVideo>().record("$film#comments")
        assertNotNull(WatchList.find(videos, film))
        val routed = emptyList<WatchedVideo>().record("https://tv.example/#/watch/1").record("https://tv.example/#/watch/2")
        assertEquals(2, routed.size)
    }

    @Test
    fun whatTheHistoryForgetsIsForgotten() {
        val videos = emptyList<WatchedVideo>().record(now = 1).record(other, now = 2)
        assertEquals(listOf(other), WatchList.forget(videos, listOf("$film#top")).map { it.url })
        assertEquals(listOf(other), WatchList.forgetBefore(videos, 2).map { it.url })
        assertEquals(emptyList<WatchedVideo>(), WatchList.forgetBefore(videos, Long.MAX_VALUE))
    }
}
