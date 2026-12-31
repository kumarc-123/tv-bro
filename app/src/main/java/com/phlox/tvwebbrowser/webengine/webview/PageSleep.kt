package com.phlox.tvwebbrowser.webengine.webview

/**
 * Whether the view of a page is paused: while its tab or the activity is ([paused]), and while the built-in player
 * plays its video ([asleep]), also when the activity goes away and comes back meanwhile. [apply] gets each change.
 */
class PageSleep(private val apply: (paused: Boolean) -> Unit) {
    var paused = false
        set(value) {
            field = value
            //also when nothing changed: a view made since then has to be told
            apply(value || asleep)
        }

    var asleep = false
        set(value) {
            if (field == value) return
            field = value
            if (!paused) apply(value)
        }
}
