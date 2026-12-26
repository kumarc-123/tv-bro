package com.phlox.tvwebbrowser.home

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The file of the list (org.json is Android's) */
@RunWith(RobolectricTestRunner::class)
class WatchProgressTest {
    @Test
    fun theListComesBackFromItsFile() {
        val videos = listOf(
            WatchedVideo("https://kino.example/film", "ನೋಡಿ \"Film\"", 600.5, 3600.0, 123456789012, "a.webp"),
            WatchedVideo("https://kino.example/other", "", 30.0, 180.0, 1)
        )
        assertEquals(videos, WatchProgress.fromJson(WatchProgress.toJson(videos)))
    }
}
