package com.phlox.tvwebbrowser.webengine.webview

import org.junit.Assert.assertEquals
import org.junit.Test

/** The page under the built-in player sleeps, whatever the activity does meanwhile */
class PageSleepTest {
    private val calls = ArrayList<Boolean>()
    private val sleep = PageSleep { calls += it }

    @Test
    fun itSleepsUntilThePlayerCloses() {
        sleep.asleep = true
        assertEquals(listOf(true), calls)
        //the app goes away and comes back with the player open
        sleep.paused = true
        sleep.paused = false
        assertEquals(listOf(true, true, true), calls)
        sleep.asleep = false
        assertEquals(false, calls.last())
    }

    @Test
    fun aTabInTheBackgroundIsNotWoken() {
        sleep.asleep = true
        sleep.paused = true
        calls.clear()
        sleep.asleep = false
        assertEquals(emptyList<Boolean>(), calls)
        sleep.paused = false
        assertEquals(listOf(false), calls)
    }
}
