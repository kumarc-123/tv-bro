package com.phlox.tvwebbrowser.widgets.cursor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.ViewConfigurationCompat
import androidx.core.view.WindowInsetsCompat
import com.phlox.tvwebbrowser.AppContext
import com.phlox.tvwebbrowser.utils.DPADNavigationEventsAdapter


/**
 * Created by PDT on 25.08.2016.
 */
class CursorLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null):
    FrameLayout(context, attrs), PointerTarget {
    var cursorEnabled: Boolean
        get() = !willNotDraw()
        set(value) {
            if (value == cursorEnabled) return
            // the page must not keep a press or a hover whose end can no longer reach the cursor
            if (!value) cursorDrawerDelegate.cancelActiveGestures()
            setWillNotDraw(!value)
        }
    lateinit var cursorDrawerDelegate: CursorDrawerDelegate
    /**
     * The cursor, a small view in the overlay of the layout (not a child: the page stays the only one). Moving it only
     * moves its render node, so the system draws the places it leaves and goes to and not the whole page again.
     */
    private var cursorView: CursorView? = null
    private val inputEventsAdapter = DPADNavigationEventsAdapter(
        onDirection = { x, y -> cursorDrawerDelegate.setDirection(x, y) },
        onKeyEvent = { keyEvent -> cursorDrawerDelegate.dispatchKeyEvent(keyEvent) },
        analogStickNavigationEnabled = { !AppContext.provideConfig().disableMotionAxesDpadNavigation },
        isSoftwareKeyboardVisible = ::isSoftwareKeyboardVisible,
    )

    private fun isSoftwareKeyboardVisible(): Boolean =
        ViewCompat.getRootWindowInsets(rootView)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    /** Set by an engine that finds the targets of its pages: the arrows then jump between them */
    var targetFinder: TargetFinder? = null
    /** Null until `init`, where the layout is set to draw */
    private var targetNavigator: TargetNavigator? = null
    private var targetView: TargetView? = null

    /** Another page starts */
    fun onPageStarted() {
        targetNavigator?.reset()
        cursorDrawerDelegate.onPageStarted()
    }

    /** The page moved under the cursor */
    fun onPageScrolled() {
        targetNavigator?.onScrolled()
    }

    init {
        init()
    }

    private fun init() {
        if (isInEditMode) {
            return
        }
        setWillNotDraw(false)
        cursorDrawerDelegate = CursorDrawerDelegate(context, this, this)
        cursorDrawerDelegate.init()
        cursorView = CursorView(context, cursorDrawerDelegate).also { overlay.add(it) }
        targetNavigator = TargetNavigator(cursorDrawerDelegate,
            finder = { targetFinder?.takeIf { AppContext.provideConfig().jumpBetweenTargets } })
        targetView = TargetView(context, cursorDrawerDelegate).also { overlay.add(it) }
        cursorDrawerDelegate.onCursorChanged = ::updateCursorView
    }

    private fun updateCursorView() {
        cursorView?.update(shown = drawsCursor)
        targetView?.update(shown = !isInEditMode && !willNotDraw() && !cursorHidden && cursorDrawerDelegate.drawsTarget)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (isInEditMode || willNotDraw()) {
            return
        }
        cursorDrawerDelegate.onSizeChanged(w, h, ow, oh)
    }

    override fun setWillNotDraw(willNotDraw: Boolean) {
        inputEventsAdapter.resetState()
        targetNavigator?.reset()
        super.setWillNotDraw(willNotDraw)
        updateCursorView()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!isInEditMode && !hasWindowFocus) cursorDrawerDelegate.endHover()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (willNotDraw()) return super.dispatchKeyEvent(event)

        //the keys of the soft keyboard are its own (the adapter lets them go)
        if (!isSoftwareKeyboardVisible() && targetNavigator?.dispatchKeyEvent(event) == true) return true
        if (inputEventsAdapter.dispatchKeyEvent(event)) {
            return true
        }

        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (willNotDraw()) return super.dispatchGenericMotionEvent(event)

        if (inputEventsAdapter.dispatchGenericMotionEvent(event)) {
            return true
        }

        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchSyntheticTouch(event: MotionEvent): Boolean =
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) dispatchMouseToChild(event, touch = true)
        else dispatchTouchEvent(event)

    /** Not through the D-pad adapter: the hover and wheel events of the cursor go to the page */
    override fun dispatchSyntheticGenericMotion(event: MotionEvent): Boolean =
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) dispatchMouseToChild(event, touch = false)
        else super.dispatchGenericMotionEvent(event)

    /** The child the mouse of the cursor hovers, which got its hover enter */
    private var hoveredChild: View? = null

    /**
     * A mouse event of the cursor goes straight to the child under its point. A ViewGroup finds that child by
     * the cursor position of a mouse event (Android 14+), which an event an app makes does not have right: on a
     * display with an overridden size (`wm size`, a 4K panel shown at 1080p) the right half of the page got no
     * clicks, wheel or hover. The hover enter and exit the ViewGroup would add are added here.
     */
    private fun dispatchMouseToChild(event: MotionEvent, touch: Boolean): Boolean {
        val child = childUnder(event.x, event.y)
        val action = event.actionMasked
        val hovered = hoveredChild
        if (!touch && hovered != null && (hovered !== child || action == MotionEvent.ACTION_HOVER_EXIT)) {
            hoveredChild = null
            dispatchToChild(hovered, event, MotionEvent.ACTION_HOVER_EXIT, touch = false)
            if (action == MotionEvent.ACTION_HOVER_EXIT) return true
        }
        if (child == null) return false
        if (!touch && action == MotionEvent.ACTION_HOVER_MOVE && hoveredChild == null) {
            hoveredChild = child
            dispatchToChild(child, event, MotionEvent.ACTION_HOVER_ENTER, touch = false)
        }
        if (action == MotionEvent.ACTION_HOVER_EXIT) return false
        return dispatchToChild(child, event, null, touch)
    }

    private fun childUnder(x: Float, y: Float): View? {
        for (i in childCount - 1 downTo 0) {
            val child = getChildAt(i)
            if (child.visibility != VISIBLE) continue
            val childX = x + scrollX - child.left
            val childY = y + scrollY - child.top
            if (childX >= 0 && childY >= 0 && childX < child.width && childY < child.height) return child
        }
        return null
    }

    private fun dispatchToChild(child: View, event: MotionEvent, action: Int?, touch: Boolean): Boolean {
        val copy = MotionEvent.obtain(event)
        try {
            if (action != null) copy.action = action
            copy.offsetLocation((scrollX - child.left).toFloat(), (scrollY - child.top).toFloat())
            return if (touch) child.dispatchTouchEvent(copy) else child.dispatchGenericMotionEvent(copy)
        } finally {
            copy.recycle()
        }
    }

    /** Set by the engine, which knows how its page takes a mouse press */
    override var mouseClicks: MouseClicks = MouseClicks.BUTTON_STATE

    /** WebView scrolls by the scroll factor of the system for one wheel click */
    override val wheelScrollFactor: Float
        get() = ViewConfigurationCompat.getScaledVerticalScrollFactor(ViewConfiguration.get(context), context)

    /** The page is drawn without the cursor (a picture of the screen is taken), see [drawsCursor] */
    var cursorHidden = false
        set(value) {
            if (field == value) return
            field = value
            updateCursorView()
        }

    /** The cursor is on the screen now */
    val drawsCursor: Boolean
        get() = !isInEditMode && !willNotDraw() && !cursorHidden && cursorDrawerDelegate.drawsCursor

    /** The frame around the target the remote is on: a marigold line in a dark one, seen on any page */
    @SuppressLint("ViewConstructor")
    private class TargetView(context: Context, private val delegate: CursorDrawerDelegate) : View(context) {
        private val density = resources.displayMetrics.density
        private val gap = 3 * density
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val frame = RectF()

        init {
            visibility = INVISIBLE
        }

        fun update(shown: Boolean) {
            visibility = if (shown) VISIBLE else INVISIBLE
            val target = delegate.jumpTarget
            if (!shown || target == null) return
            val outset = gap + 4 * density
            layout((target.left - outset).toInt(), (target.top - outset).toInt(),
                (target.right + outset).toInt(), (target.bottom + outset).toInt())
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val inset = 3 * density
            frame.set(inset, inset, width - inset, height - inset)
            val radius = 8 * density
            line.color = OUTLINE
            line.strokeWidth = 6 * density
            canvas.drawRoundRect(frame, radius, radius, line)
            line.color = if (delegate.pressed) PRESSED else COLOR
            line.strokeWidth = 3.5f * density
            canvas.drawRoundRect(frame, radius, radius, line)
        }

        private companion object {
            const val COLOR = 0xFFFFB72B.toInt()
            const val PRESSED = 0xFFF2F5EC.toInt()
            const val OUTLINE = 0xCC10211E.toInt()
        }
    }

    @SuppressLint("ViewConstructor")
    private class CursorView(context: Context, private val delegate: CursorDrawerDelegate) : View(context) {
        private val center = delegate.cursorMaxRadius
        private var drawnLook: CursorDrawerDelegate.Look? = null

        init {
            visibility = INVISIBLE
            // the overlay lays out nothing
            layout(0, 0, center * 2, center * 2)
        }

        fun update(shown: Boolean) {
            visibility = if (shown) VISIBLE else INVISIBLE
            if (!shown) return
            translationX = delegate.cursorPosition.x - center
            translationY = delegate.cursorPosition.y - center
            val look = delegate.look
            if (look != drawnLook) {
                drawnLook = look
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) = delegate.drawCursor(canvas, center.toFloat(), center.toFloat())
    }
}
