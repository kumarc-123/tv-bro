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

    /** The main page of the site of a page: "https://example.com/" of "https://example.com/films/3?t=5"; null for no web page */
    fun mainPageOf(url: String): String? {
        val uri = try { URI(url.trim().substringBefore('#').substringBefore('?').replace(" ", "%20")) } catch (e: Exception) { null }
        val scheme = uri?.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: return null
        val host = uri.host?.lowercase()?.ifEmpty { null } ?: return null
        return "$scheme://$host" + (if (uri.port >= 0) ":${uri.port}" else "") + "/"
    }

    /** The host without "www." and "m." */
    fun hostOf(url: String): String? {
        val host = try { URI(url.trim()).host } catch (e: Exception) { null } ?: return null
        return host.lowercase().removePrefix("www.").removePrefix("m.").ifEmpty { null }
    }
}
