package com.phlox.tvwebbrowser.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePlaybackTest {
    private var time = 1000L
    private val url = "https://kino.example/film"
    private val resume = ResumePlayback { time }.apply { start(WatchedVideo(url, "Film", 600.0, 3600.0, 1)) }

    @Test
    fun theVideoIsMovedOnce() {
        assertTrue(resume.waitsFor(url))
        assertEquals(600.0, resume.onMedia(url, 0.0, 3600.4)!!, 0.0)
        assertFalse(resume.waitsFor(url))
        assertNull(resume.onMedia(url, 0.0, 3600.4))
    }

    @Test
    fun anAdBeforeItIsWaitedFor() {
        assertNull(resume.onMedia(url, 0.0, 30.0))
        assertNull(resume.onMedia(url, 0.0, null))
        assertEquals(600.0, resume.onMedia(url, 1.0, 3600.0)!!, 0.0)
    }

    @Test
    fun anotherLongVideoOfThePageEndsIt() {
        assertNull(resume.onMedia(url, 0.0, 1200.0))
        assertFalse(resume.waitsFor(url))
    }

    @Test
    fun aSiteThatRemembersThePlaceIsLeftAlone() {
        assertNull(resume.onMedia(url, 598.0, 3600.0))
        assertFalse(resume.waitsFor(url))
    }

    @Test
    fun otherPagesAreNotMoved() {
        assertNull(resume.onMedia("https://kino.example/other", 0.0, 3600.0))
        assertTrue(resume.waitsFor(url))
    }

    @Test
    fun itDoesNotWaitForever() {
        time += ResumePlayback.TIMEOUT_MS + 1
        assertFalse(resume.waitsFor(url))
        assertNull(resume.onMedia(url, 0.0, 3600.0))
    }
}
