package com.phlox.tvwebbrowser.webengine.webview

import android.content.Context
import android.graphics.RectF
import android.util.Log
import android.view.View
import android.webkit.WebView
import com.phlox.tvwebbrowser.widgets.cursor.Jump
import com.phlox.tvwebbrowser.widgets.cursor.JumpDirection
import com.phlox.tvwebbrowser.widgets.cursor.TargetFinder
import org.json.JSONObject

/**
 * Finds the buttons, links and fields of the page of [webView] for the arrows of the remote with
 * `assets/page_targets.js`, asked at each press (it leaves nothing in the page). The cursor is over [surface].
 */
class PageTargets(private val webView: WebView, private val surface: View) : TargetFinder {
    companion object {
        private const val TAG = "PageTargets"
        private var script: String? = null

        private fun script(context: Context): String = script
            ?: context.assets.open("page_targets.js").bufferedReader().use { it.readText() }.also { script = it }

        /** The answer of the script; one it could not give (the page broke something it uses) lets the cursor move */
        fun parse(answer: String?): Jump {
            if (answer == null || !answer.startsWith("{")) return Jump.Free
            return try {
                val json = JSONObject(answer)
                fun number(name: String) = json.getDouble(name).toFloat()
                when (json.getString("k")) {
                    "to" -> Jump.To(number("x"), number("y"), RectF(number("l"), number("t"), number("r"), number("b")))
                    "scroll" -> Jump.Scrolled
                    "none" -> Jump.None
                    else -> Jump.Free
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unknown answer", e)
                Jump.Free
            }
        }
    }

    override fun find(direction: JumpDirection, x: Float, y: Float, repeat: Boolean, onResult: (Jump) -> Unit) {
        val call = "${script(webView.context)}(${direction.ordinal},$x,$y,${surface.width},${surface.height},$repeat)"
        webView.evaluateJavascript(call) { onResult(parse(it)) }
    }
}
