package com.phlox.tvwebbrowser.home

import com.phlox.tvwebbrowser.model.HomePageLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {
    private fun links(count: Int) = (1..count).map { HomePageLink("Site $it", "https://site$it.example/", order = it - 1) }

    private fun HomeState.urlOf(digit: Int) = (key(digit) as? HomeState.Key.Open)?.url

    @Test
    fun theKeysOpenTheSitesInTheirOrder() {
        val state = HomeState(HomeState.sitesOf(links(12)), canEditSites = true, lastPage = "https://last.example/")
        assertEquals("https://site1.example/", state.urlOf(1))
        assertEquals("https://site9.example/", state.urlOf(9))
        assertEquals("https://last.example/", state.urlOf(0))
        assertNull(state.addSiteDigit)
    }

    @Test
    fun theFirstFreeKeyAddsASiteOnlyToBookmarks() {
        val state = HomeState(HomeState.sitesOf(links(3)), canEditSites = true)
        assertEquals(HomeState.Key.AddSite, state.key(4))
        assertNull(state.key(5))
        assertNull(state.key(0))
        assertNull(state.copy(canEditSites = false).key(4))
    }

    @Test
    fun theFocusGoesOnlyToWhatIsThere() {
        val state = HomeState(HomeState.sitesOf(links(1)))
        assertEquals(HomeFocus.KEY_1, firstFocus(state))
        assertTrue(canFocus(HomeFocus.KEY_1, state))
        assertFalse(canFocus(HomeFocus.KEY_2, state))
        assertFalse(canFocus(HomeFocus.VIDEO, state))
        assertEquals(HomeFocus.SEARCH, firstFocus(HomeState()))
        for (digit in 0..9) assertEquals("KEY_$digit", HomeFocus.ofDigit(digit).name)
    }

    @Test
    fun aVideoIsNamedAfterTheKeyOfItsSite() {
        val sites = HomeState.sitesOf(listOf(HomePageLink("Kino - films online", "https://www.kino.example/")))
        assertEquals("Kino", HomeState.siteOf("https://kino.example/film/1", sites))
        assertEquals("other.example", HomeState.siteOf("https://www.other.example/x", sites))
    }

    @Test
    fun titlesAreShortened() {
        assertEquals("Wikipedia", SiteNames.nameOf("Wikipedia - the free encyclopedia", "https://www.wikipedia.org"))
        assertEquals("Itch.io", SiteNames.nameOf("Itch.io", "https://itch.io/games"))
        assertEquals("example.com", SiteNames.nameOf(" ", "https://www.example.com/a"))
        assertEquals("- x", SiteNames.nameOf("- x", "https://www.example.com/a"))
    }
}
