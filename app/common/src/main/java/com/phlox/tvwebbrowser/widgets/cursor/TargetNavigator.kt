package com.phlox.tvwebbrowser.widgets.cursor

import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.phlox.tvwebbrowser.utils.DPADNavigationEventsAdapter

/** Where the arrows of the remote go from the cursor, in the order `page_targets.js` takes them */
enum class JumpDirection(val keyCode: Int, val x: Int, val y: Int) {
    LEFT(KeyEvent.KEYCODE_DPAD_LEFT, -1, 0), UP(KeyEvent.KEYCODE_DPAD_UP, 0, -1),
    RIGHT(KeyEvent.KEYCODE_DPAD_RIGHT, 1, 0), DOWN(KeyEvent.KEYCODE_DPAD_DOWN, 0, 1)
}

/** What a page has in a direction */
sealed interface Jump {
    /** A button, a link or a field with its [bounds]; it is clicked at ([x], [y]) (pixels of the cursor surface) */
    data class To(val x: Float, val y: Float, val bounds: RectF) : Jump
    /** Nothing near: the page was scrolled */
    data object Scrolled : Jump
    /** What is under the cursor can not be looked into (a frame of another site): it moves freely there */
    data object Free : Jump
    data object None : Jump
}

/** Finds what the page shown has next to the cursor; an engine gives it to its cursor surface */
fun interface TargetFinder {
    /** [repeat]: the key is held. [onResult] is called on the main thread, once */
    fun find(direction: JumpDirection, x: Float, y: Float, repeat: Boolean, onResult: (Jump) -> Unit)
}

/**
 * The arrows of the remote jump between the targets of the page ([TargetFinder]) instead of moving the cursor over it:
 * the cursor goes to the target at once, so OK clicks it as ever, and a frame around it shows in place of the cursor.
 * Where the page can not tell its targets the key goes to [free], the moving cursor, until it is let go. Diagonal keys,
 * hats and sticks always move the cursor.
 */
class TargetNavigator(
    private val delegate: CursorDrawerDelegate,
    /** Null while the arrows move the cursor */
    private val finder: () -> TargetFinder?,
    /** Gives a key to the moving cursor */
    private val free: (KeyEvent) -> Unit,
) {
    companion object {
        /** A page that does not answer (its script runs) lets the cursor move */
        const val TIMEOUT_MS = 600L
        /** The time between the jumps of a held key: the eye has to follow */
        const val REPEAT_MS = 110L
        /** The way a short press moves the cursor over what can not be looked into, of the screen height */
        private const val FREE_STEP = 0.07f
    }

    private val handler = Handler(Looper.getMainLooper())
    private var held: KeyEvent? = null
    /** The key moves the cursor until it is let go */
    private var freeKey = 0
    private var request = 0
    private var waiting: JumpDirection? = null
    /** Pressed while the page looked for the one before */
    private var next: JumpDirection? = null
    private var lastJump = 0L

    /** @return false if the key is for the moving cursor */
    fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = JumpDirection.entries.find { it.keyCode == event.keyCode } ?: return false
        if (event.action == KeyEvent.ACTION_UP) {
            if (held?.keyCode == event.keyCode) held = null
            if (freeKey != event.keyCode) return true
            freeKey = 0
            return false
        }
        if (finder() == null || delegate.canHandleBackNavigation() ||
            DPADNavigationEventsAdapter.isSynthesizedFromMotion(event)) return false
        val repeat = event.repeatCount > 0
        if (freeKey == event.keyCode && repeat) return false
        held = KeyEvent(event)
        when {
            waiting != null -> if (!repeat) next = direction
            repeat && SystemClock.uptimeMillis() - lastJump < REPEAT_MS -> {}
            else -> find(direction, repeat)
        }
        return true
    }

    fun reset() {
        request++
        handler.removeCallbacksAndMessages(null)
        waiting = null
        next = null
        held = null
        freeKey = 0
    }

    private fun find(direction: JumpDirection, repeat: Boolean) {
        val finder = finder() ?: return
        val id = ++request
        waiting = direction
        handler.postDelayed({ onResult(id, Jump.Free) }, TIMEOUT_MS)
        finder.find(direction, delegate.cursorPosition.x, delegate.cursorPosition.y, repeat) { onResult(id, it) }
    }

    private fun onResult(id: Int, jump: Jump) {
        val direction = waiting ?: return
        if (id != request) return
        request++
        handler.removeCallbacksAndMessages(null)
        waiting = null
        lastJump = SystemClock.uptimeMillis()
        when (jump) {
            is Jump.To -> delegate.jumpTo(jump.x, jump.y, jump.bounds)
            Jump.Scrolled -> delegate.leaveTarget()
            Jump.Free -> {
                val key = held?.takeIf { it.keyCode == direction.keyCode }
                if (key != null) {
                    freeKey = key.keyCode
                    free(key)
                } else {
                    val step = delegate.surfaceHeight * FREE_STEP
                    delegate.moveTo(delegate.cursorPosition.x + direction.x * step, delegate.cursorPosition.y + direction.y * step)
                }
            }
            Jump.None -> delegate.keepShown()
        }
        next?.let {
            next = null
            find(it, repeat = false)
        }
    }
}
