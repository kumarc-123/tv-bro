package com.phlox.tvwebbrowser.widgets.cursor

import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.phlox.tvwebbrowser.utils.DPADNavigationEventsAdapter
import kotlin.math.abs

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
    /** Nothing above, the page is at its top: what the browser has over the page is next */
    data object Top : Jump
}

/** Where the remote is on the page */
class JumpOrigin(
    val x: Float, val y: Float,
    /** The target it is on; null when it is on none */
    val target: RectF?,
    /** The user went into it with OK: the cursor moves freely in a frame of another site then */
    val inside: Boolean
)

/** What the page has around the remote, looked up before a key is pressed */
class Surroundings(
    /** What each direction leads to; one that is not here has to be asked for (the page would scroll) */
    val near: Map<JumpDirection, Jump>,
    /** The target the remote is on, as it is now; null if it is not there any more */
    val here: Jump.To?
)

/** Finds what the page shown has next to the cursor; an engine gives it to its cursor surface */
fun interface TargetFinder {
    /** [repeat]: the key is held. [onResult] is called on the main thread, once */
    fun find(direction: JumpDirection, origin: JumpOrigin, repeat: Boolean, onResult: (Jump) -> Unit)

    /** Looks around without changing the page; [onResult] is called on the main thread, once */
    fun look(origin: JumpOrigin, onResult: (Surroundings?) -> Unit) = onResult(null)
}

/**
 * The arrows of the remote jump between the targets of the page ([TargetFinder]) instead of moving the cursor over it:
 * the cursor goes to the target at once, so OK clicks it as ever, and a frame around it shows in place of the cursor.
 * Once it is there the page is asked for what is around it ([TargetFinder.look]), so the next press goes there at
 * once, also while the scripts of the page are busy. Where the page can not tell its targets a press moves the cursor by
 * a step, and the repeats of a held key go to the moving cursor until it is let go. Diagonal keys, hats and sticks always
 * move the cursor.
 */
class TargetNavigator(
    private val delegate: CursorDrawerDelegate,
    /** Null while the arrows move the cursor */
    private val finder: () -> TargetFinder?,
) {
    companion object {
        /** A page that does not answer (its script runs) lets the cursor move */
        const val TIMEOUT_MS = 900L
        /** The time between the jumps of a held key: the eye has to follow */
        const val REPEAT_MS = 110L
        /** The way a short press moves the cursor over what can not be looked into, of the screen height */
        private const val FREE_STEP = 0.07f
        /** Presses that wait for the one before: more would go on after the user stopped */
        private const val MAX_WAITING = 3
        private val OK_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A)
        /** After a jump, when the page is looked at: once the hover has come, and once what it opens has */
        val LOOK_AT_MS = listOf(80L, 600L)
        /** What was seen around the remote counts this long: pages change by themselves */
        const val LOOK_VALID_MS = 4000L
        /** The target moved on the page by more than this (pixels): the frame follows it */
        private const val MOVED = 6f
    }

    private val handler = Handler(Looper.getMainLooper())
    private var held: KeyEvent? = null
    /** The key moves the cursor until it is let go */
    private var freeKey = 0
    private var request = 0
    private var waiting: JumpDirection? = null
    /** Pressed while the page looked for the one before */
    private val next = ArrayDeque<JumpDirection>()
    private var surroundings: Surroundings? = null
    private var lookedAt = 0L
    /** Counts the looks: one the remote went on from is not taken */
    private var look = 0
    private val lookHandler = Handler(Looper.getMainLooper())
    private var lastJump = 0L

    /** @return false if the key is for the moving cursor */
    fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = JumpDirection.entries.find { it.keyCode == event.keyCode } ?: run {
            //OK changes the page or goes into a player
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.keyCode in OK_KEYS && delegate.drawsTarget) delegate.insideTarget = true
                forget()
            }
            return false
        }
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
            waiting != null -> if (!repeat && next.size < MAX_WAITING) next += direction
            repeat && SystemClock.uptimeMillis() - lastJump < REPEAT_MS -> {}
            else -> find(direction, repeat)
        }
        return true
    }

    fun reset() {
        request++
        handler.removeCallbacksAndMessages(null)
        waiting = null
        next.clear()
        held = null
        freeKey = 0
        delegate.insideTarget = false
        forget()
    }

    private fun forget() {
        look++
        lookHandler.removeCallbacksAndMessages(null)
        surroundings = null
    }

    /** The page scrolled: what was seen is elsewhere now */
    fun onScrolled() = if (delegate.drawsTarget) lookAround() else forget()

    private fun origin() = JumpOrigin(delegate.cursorPosition.x, delegate.cursorPosition.y, delegate.jumpTarget, delegate.insideTarget)

    private fun lookAround() {
        forget()
        val id = look
        for (delay in LOOK_AT_MS) lookHandler.postDelayed({
            if (waiting == null) finder()?.look(origin()) { onLook(id, it) }
        }, delay)
    }

    private fun onLook(id: Int, seen: Surroundings?) {
        if (id != look || waiting != null) return
        surroundings = seen
        lookedAt = SystemClock.uptimeMillis()
        val here = seen?.here ?: return
        val shown = delegate.jumpTarget ?: return
        if (delegate.pressed || !delegate.drawsTarget) return
        val moved = maxOf(abs(here.bounds.left - shown.left), abs(here.bounds.top - shown.top),
            abs(here.bounds.right - shown.right), abs(here.bounds.bottom - shown.bottom))
        if (moved > MOVED) delegate.jumpTo(here.x, here.y, here.bounds)
    }

    private fun find(direction: JumpDirection, repeat: Boolean) {
        val finder = finder() ?: return
        val id = ++request
        waiting = direction
        val seen = surroundings?.near?.get(direction)?.takeIf { SystemClock.uptimeMillis() - lookedAt < LOOK_VALID_MS }
        forget()
        if (seen != null) {
            onResult(id, seen)
            return
        }
        handler.postDelayed({ onResult(id, Jump.Free) }, TIMEOUT_MS)
        finder.find(direction, origin(), repeat) { onResult(id, it) }
    }

    private fun onResult(id: Int, jump: Jump) {
        val direction = waiting ?: return
        if (id != request) return
        request++
        handler.removeCallbacksAndMessages(null)
        waiting = null
        lastJump = SystemClock.uptimeMillis()
        //on no target the arrows always do something: a cursor that only shows looks broken
        val end = if (jump == Jump.Top) {
            if (delegate.callback?.onPageTop() == true) {
                next.clear()
                held = null
                return
            }
            Jump.None
        } else jump
        when (val way = if (end == Jump.None && delegate.jumpTarget == null) Jump.Free else end) {
            is Jump.To -> {
                delegate.jumpTo(way.x, way.y, way.bounds)
                lookAround()
            }
            Jump.Scrolled -> delegate.leaveTarget()
            Jump.Free -> {
                //a step at once, also while the key is still down: the moving cursor starts so slowly that a short press
                //would move it by a few pixels only. The repeats of a held key move it on
                delegate.stepBy(direction.x, direction.y, delegate.surfaceHeight * FREE_STEP)
                if (held?.keyCode == direction.keyCode) freeKey = direction.keyCode
            }
            Jump.None, Jump.Top -> {
                delegate.keepShown()
                lookAround()
            }
        }
        next.removeFirstOrNull()?.let { find(it, repeat = false) }
    }
}
