package com.phlox.tvwebbrowser.webengine.webview

import android.content.Context
import android.graphics.RectF
import android.util.Log
import android.view.View
import android.webkit.WebView
import com.phlox.tvwebbrowser.widgets.cursor.Jump
import com.phlox.tvwebbrowser.widgets.cursor.JumpDirection
import com.phlox.tvwebbrowser.widgets.cursor.JumpOrigin
import com.phlox.tvwebbrowser.widgets.cursor.Surroundings
import com.phlox.tvwebbrowser.widgets.cursor.TargetFinder
import org.json.JSONObject

/**
 * Finds the buttons, links and fields of the page of [webView] for the arrows of the remote with
 * `assets/page_targets.js`, asked at each press (it leaves nothing in the page). The cursor is over [surface].
 */
class PageTargets(private val webView: WebView, private val surface: View) : TargetFinder {
    companion object {
        private const val TAG = "PageTargets"
        /** The direction of the script that only looks */
        private const val LOOK = -1
        private var script: String? = null

        private fun script(context: Context): String = script
            ?: context.assets.open("page_targets.js").bufferedReader().use { it.readText() }.also { script = it }

        /** The answer of the script; one it could not give (the page broke something it uses) lets the cursor move */
        fun parse(answer: String?): Jump {
            if (answer == null || !answer.startsWith("{")) return Jump.Free
            return try {
                jump(JSONObject(answer))
            } catch (e: Exception) {
                Log.w(TAG, "Unknown answer", e)
                Jump.Free
            }
        }

        private fun jump(json: JSONObject): Jump {
            fun number(name: String) = json.getDouble(name).toFloat()
            return when (json.getString("k")) {
                "to" -> Jump.To(number("x"), number("y"), RectF(number("l"), number("t"), number("r"), number("b")))
                "scroll" -> Jump.Scrolled
                "none" -> Jump.None
                else -> Jump.Free
            }
        }

        /** The answer of the script that only looked; null if it gave none */
        fun parseSurroundings(answer: String?): Surroundings? {
            if (answer == null || !answer.startsWith("{")) return null
            return try {
                val json = JSONObject(answer)
                val near = json.getJSONArray("near")
                val jumps = JumpDirection.entries.mapNotNull { direction ->
                    near.optJSONObject(direction.ordinal)?.let { direction to jump(it) }
                }.toMap()
                Surroundings(jumps, json.optJSONObject("here")?.let { jump(it) as? Jump.To })
            } catch (e: Exception) {
                Log.w(TAG, "Unknown answer", e)
                null
            }
        }
    }

    override fun find(direction: JumpDirection, origin: JumpOrigin, repeat: Boolean, onResult: (Jump) -> Unit) =
        webView.evaluateJavascript(call(direction.ordinal, origin, repeat)) { onResult(parse(it)) }

    override fun look(origin: JumpOrigin, onResult: (Surroundings?) -> Unit) =
        webView.evaluateJavascript(call(LOOK, origin, repeat = false)) { onResult(parseSurroundings(it)) }

    private fun call(direction: Int, origin: JumpOrigin, repeat: Boolean): String {
        val target = origin.target
        val bounds = when {
            origin.inside -> "null"
            target == null -> "[]"
            else -> "[${target.left},${target.top},${target.right},${target.bottom}]"
        }
        return "${script(webView.context)}($direction,${origin.x},${origin.y},${surface.width},${surface.height},$repeat,$bounds)"
    }
}
