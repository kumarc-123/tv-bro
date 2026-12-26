package com.phlox.tvwebbrowser.home

import java.net.URI

/** Short names of sites for the keys of the home screen: titles of pages are often slogans */
object SiteNames {
    private val SEPARATORS = listOf(" - ", " – ", " — ", " | ", " · ", ": ")

    /** The first part of the [title] ("Wikipedia - the free encyclopedia" is "Wikipedia"), else the host */
    fun nameOf(title: String, url: String): String {
        val text = title.trim()
        val end = SEPARATORS.map { text.indexOf(it) }.filter { it > 0 }.minOrNull() ?: text.length
        return text.substring(0, end).trim().ifEmpty { hostOf(url) ?: url }
    }

    /** The host without "www." and "m." */
    fun hostOf(url: String): String? {
        val host = try { URI(url.trim()).host } catch (e: Exception) { null } ?: return null
        return host.lowercase().removePrefix("www.").removePrefix("m.").ifEmpty { null }
    }
}
