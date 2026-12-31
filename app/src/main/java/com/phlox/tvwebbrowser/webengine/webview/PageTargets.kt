package com.phlox.tvwebbrowser.webengine.webview

import android.content.Context
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.WebView
import com.phlox.tvwebbrowser.widgets.cursor.Jump
import com.phlox.tvwebbrowser.widgets.cursor.JumpDirection
import com.phlox.tvwebbrowser.widgets.cursor.JumpOrigin
import com.phlox.tvwebbrowser.widgets.cursor.Surroundings
import com.phlox.tvwebbrowser.widgets.cursor.TargetFinder
import org.json.JSONObject
import java.util.UUID

/**
 * Finds the buttons, links and fields of the page of [webView] for the arrows of the remote with
 * `assets/page_targets.js`, asked at each press (it leaves nothing in the page). The cursor is over [surface]. The script
 * can not see into a frame of another site (a player, mostly): it asks the script in that frame, whose answer comes to
 * [onFrameAnswer] from the listener of [WebViewEx]; when that has nothing that way the page goes on after the frame.
 */
class PageTargets(private val webView: WebView, private val surface: View) : TargetFinder {
    private class Question(val id: String, val direction: JumpDirection, val origin: JumpOrigin, val repeat: Boolean,
                           val leave: Boolean, val scrolled: Boolean, val onResult: (Jump) -> Unit)

    private val handler = Handler(Looper.getMainLooper())
    private var question: Question? = null

    init {
        (webView as? WebViewEx)?.setFrameTargetsListener(::onFrameAnswer)
    }

    companion object {
        private const val TAG = "PageTargets"
        /** The direction of the script that only looks */
        private const val LOOK = -1
        /** A frame answers within its look and the wait for the buttons of its player (150 ms) */
        private const val FRAME_TIMEOUT_MS = 500L
        private const val SCROLL_MS = 120L

        /** The script left the answer to the frame the remote is on */
        fun asksFrame(answer: String?) = answer == "{\"k\":\"frame\"}"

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
                "top" -> Jump.Top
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
        ask(Question(newId(), direction, origin, repeat, leave = false, scrolled = false, onResult))

    /** Not to be guessed by a page: it could move the remote */
    private fun newId() = UUID.randomUUID().toString()

    private fun ask(question: Question) {
        handler.removeCallbacksAndMessages(null)
        this.question = question
        val way = "{id:'${question.id}',leave:${question.leave}}"
        webView.evaluateJavascript(call(question.direction.ordinal, question.origin, question.repeat, way)) { answer ->
            //the frame may have answered already
            if (this.question !== question) return@evaluateJavascript
            if (asksFrame(answer)) {
                //a frame without the script (a sandbox, an old WebView): the cursor moves in it
                handler.postDelayed({ finish(question, Jump.Free) }, FRAME_TIMEOUT_MS)
            } else {
                finish(question, parse(answer))
            }
        }
    }

    private fun finish(question: Question, jump: Jump) {
        if (this.question !== question) return
        handler.removeCallbacksAndMessages(null)
        this.question = null
        question.onResult(jump)
    }

    fun onFrameAnswer(id: String, answer: JSONObject) {
        val question = question?.takeIf { it.id == id } ?: return
        when (answer.optString("k")) {
            "none" -> ask(Question(newId(), question.direction, question.origin, question.repeat, leave = true,
                scrolled = question.scrolled, question.onResult))
            "again" -> if (question.scrolled) finish(question, Jump.Scrolled) else {
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed({
                    if (this.question === question) ask(Question(newId(), question.direction, question.origin,
                        question.repeat, leave = false, scrolled = true, question.onResult))
                }, SCROLL_MS)
            }
            else -> finish(question, parse(answer.toString()))
        }
    }

    override fun look(origin: JumpOrigin, onResult: (Surroundings?) -> Unit) =
        webView.evaluateJavascript(call(LOOK, origin, repeat = false)) { onResult(parseSurroundings(it)) }

    private fun call(direction: Int, origin: JumpOrigin, repeat: Boolean, way: String = "null"): String {
        val target = origin.target
        val bounds = when {
            origin.inside -> "null"
            target == null -> "[]"
            else -> "[${target.left},${target.top},${target.right},${target.bottom}]"
        }
        return "${script(webView.context)}($direction,${origin.x},${origin.y},${surface.width},${surface.height},$repeat,$bounds,$way)"
    }
}
