package com.phlox.tvwebbrowser.widgets.cursor

import android.app.Activity
import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.phlox.tvwebbrowser.webengine.webview.PageTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/** The arrows of the remote on the cursor surface of an engine that finds the buttons of its page */
@RunWith(RobolectricTestRunner::class)
class TargetNavigatorTest {
    private val asked = ArrayList<JumpDirection>()
    private val origins = ArrayList<JumpOrigin>()
    private val answers = ArrayList<(Jump) -> Unit>()
    /** What the page has around the remote when it is looked at */
    private var surroundings: Surroundings? = null
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val layout = CursorLayout(activity)
    private val cursor get() = layout.cursorDrawerDelegate
    private val button = Jump.To(300f, 200f, RectF(250f, 180f, 350f, 220f))

    @Before
    fun show() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        activity.setContentView(layout)
        layout.layout(0, 0, 1920, 1080)
        layout.targetFinder = object : TargetFinder {
            override fun find(direction: JumpDirection, origin: JumpOrigin, repeat: Boolean, onResult: (Jump) -> Unit) {
                asked += direction
                origins += origin
                answers += onResult
            }

            override fun look(origin: JumpOrigin, onResult: (Surroundings?) -> Unit) = onResult(surroundings)
        }
        cursor.moveTo(100f, 200f)
    }

    private fun down(key: Int, repeat: Int = 0) =
        layout.dispatchKeyEvent(KeyEvent(0, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, key, repeat))

    private fun up(key: Int) = layout.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun anArrowGoesToTheButtonWithAFrameInPlaceOfTheCursor() {
        assertTrue(down(KeyEvent.KEYCODE_DPAD_RIGHT))
        answers.single()(button)
        assertTrue(up(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(listOf(JumpDirection.RIGHT), asked)
        assertEquals(300f, cursor.cursorPosition.x, 0f)
        assertTrue(cursor.drawsTarget)
        assertFalse(cursor.drawsCursor)
    }

    @Test
    fun aPressDuringTheSearchComesAfterItAndAHeldKeyIsSpacedOut() {
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(1, asked.size)
        answers[0](button)
        assertEquals(listOf(JumpDirection.RIGHT, JumpDirection.DOWN), asked)
        answers[1](button)
        down(KeyEvent.KEYCODE_DPAD_DOWN, repeat = 1)
        assertEquals(2, asked.size)
        pass(TargetNavigator.REPEAT_MS)
        down(KeyEvent.KEYCODE_DPAD_DOWN, repeat = 2)
        assertEquals(3, asked.size)
    }

    @Test
    fun whatWasSeenAroundTheRemoteTakesTheNextPressAtOnce() {
        val next = Jump.To(150f, 200f, RectF(100f, 180f, 200f, 220f))
        surroundings = Surroundings(mapOf(JumpDirection.RIGHT to next), button)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](button)
        pass(100)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(150f, cursor.cursorPosition.x, 0f)
        assertEquals(1, asked.size)
        //a page that scrolled, and what was seen long ago, are asked again
        surroundings = Surroundings(mapOf(JumpDirection.RIGHT to button), next)
        pass(700)
        surroundings = null
        layout.onPageScrolled()
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(2, asked.size)
    }

    /** A page that has nothing to go to yet: the cursor moves instead of only showing where it stands */
    @Test
    fun onNoTargetTheCursorNeverStandsStill() {
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        up(KeyEvent.KEYCODE_DPAD_DOWN)
        answers[0](Jump.None)
        assertTrue(cursor.cursorPosition.y > 200f)
        assertTrue(cursor.drawsCursor)
        //on a target it stays there
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[1](button)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[2](Jump.None)
        assertEquals(300f, cursor.cursorPosition.x, 0f)
        assertTrue(cursor.drawsTarget)
    }

    @Test
    fun upFromTheTopOfThePageGoesToTheBar() {
        var tops = 0
        cursor.callback = object : CursorDrawerDelegate.Callback {
            override fun onLongPress(x: Int, y: Int) {}
            override fun onPageTop(): Boolean = tops++ == 0
        }
        assertEquals(Jump.Top, PageTargets.parse("""{"k":"top"}"""))
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](button)
        up(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_DPAD_UP)
        answers[1](Jump.Top)
        assertEquals(1, tops)
        //one that does nothing leaves the remote where it is
        down(KeyEvent.KEYCODE_DPAD_UP)
        answers[2](Jump.Top)
        assertEquals(2, tops)
        assertTrue(cursor.drawsTarget)
    }

    @Test
    fun theFrameFollowsATargetThatMoved() {
        val moved = Jump.To(300f, 260f, RectF(250f, 240f, 350f, 280f))
        surroundings = Surroundings(emptyMap(), moved)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](button)
        pass(100)
        assertEquals(moved.bounds, cursor.jumpTarget)
        assertEquals(260f, cursor.cursorPosition.y, 0f)
    }

    @Test
    fun quickPressesAllCount() {
        repeat(3) {
            down(KeyEvent.KEYCODE_DPAD_RIGHT)
            up(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        for (i in 0..2) answers[i](button)
        assertEquals(3, asked.size)
    }

    @Test
    fun okGoesIntoATargetUntilTheRemoteGoesOn() {
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](button)
        down(KeyEvent.KEYCODE_DPAD_CENTER)
        up(KeyEvent.KEYCODE_DPAD_CENTER)
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(origins[1].inside)
        answers[1](button)
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        assertFalse(origins[2].inside)
        assertEquals(button.bounds, origins[2].target)
    }

    @Test
    fun overAFrameOfAnotherSiteAHeldKeyMovesTheCursorUntilItIsLetGo() {
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](Jump.Free)
        val step = cursor.cursorPosition.x
        assertTrue(step > 100f)
        down(KeyEvent.KEYCODE_DPAD_RIGHT, repeat = 1)
        pass(320)
        val x = cursor.cursorPosition.x
        assertTrue(x > step)
        assertTrue(cursor.drawsCursor)
        up(KeyEvent.KEYCODE_DPAD_RIGHT)
        pass(100)
        val stopped = cursor.cursorPosition.x
        pass(200)
        assertEquals(stopped, cursor.cursorPosition.x, 0f)
        //the next press asks again
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(2, asked.size)
    }

    @Test
    fun aShortPressThereMovesItByAStepAlsoWhenThePageDoesNotAnswer() {
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        up(KeyEvent.KEYCODE_DPAD_DOWN)
        pass(TargetNavigator.TIMEOUT_MS)
        val y = cursor.cursorPosition.y
        assertTrue(y > 200f)
        //a late answer is not taken
        answers[0](button)
        assertEquals(y, cursor.cursorPosition.y, 0f)
    }

    /** The page mostly answers while the key of a tap is still down: that tap moves the cursor as far as any */
    @Test
    fun aTapMovesTheCursorByAWholeStepWheneverThePageAnswers() {
        //the window lays the surface out at its own size first, which puts the cursor in the middle
        pass(100)
        cursor.moveTo(100f, 200f)
        val step = cursor.surfaceHeight * 0.07f
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        answers[0](Jump.Free)
        pass(80)
        up(KeyEvent.KEYCODE_DPAD_DOWN)
        pass(300)
        assertEquals(200f + step, cursor.cursorPosition.y, 0.5f)
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        up(KeyEvent.KEYCODE_DPAD_DOWN)
        answers[1](Jump.Free)
        assertEquals(200f + 2 * step, cursor.cursorPosition.y, 0.5f)
    }

    @Test
    fun aPressAgainstTheEdgeScrolls() {
        val scrolls = ArrayList<Pair<Int, Int>>()
        cursor.customScrollCallback = object : CursorDrawerDelegate.CustomScrollCallback {
            override fun onScroll(scrollX: Int, scrollY: Int): Boolean = scrolls.add(scrollX to scrollY)
        }
        cursor.moveTo(100f, 900f)
        cursor.stepBy(0, 1, 75f)
        assertEquals(0, scrolls.size)
        repeat(2) { cursor.stepBy(0, 1, 200f) }
        assertEquals(listOf(0 to 270, 0 to 270), scrolls)
        assertEquals(1079f, cursor.cursorPosition.y, 0f)
    }

    @Test
    fun afterAScrollNothingIsShownUntilOkBringsTheCursor() {
        down(KeyEvent.KEYCODE_DPAD_DOWN)
        answers[0](Jump.Scrolled)
        up(KeyEvent.KEYCODE_DPAD_DOWN)
        assertFalse(cursor.drawsTarget || cursor.drawsCursor)
        down(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(cursor.pressed)
        up(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(cursor.drawsCursor)
    }

    @Test
    fun withoutAFinderTheArrowsMoveTheCursor() {
        layout.targetFinder = null
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        pass(320)
        assertTrue(cursor.cursorPosition.x > 100f)
        assertNull(cursor.jumpTarget)
    }

    @Test
    fun theAnswersOfTheScriptAreRead() {
        assertEquals(button, PageTargets.parse("""{"k":"to","x":300,"y":200,"l":250,"t":180,"r":350,"b":220}"""))
        assertEquals(Jump.Scrolled, PageTargets.parse("""{"k":"scroll"}"""))
        assertEquals(Jump.None, PageTargets.parse("""{"k":"none"}"""))
        val seen = PageTargets.parseSurroundings(
            """{"near":[null,null,{"k":"to","x":300,"y":200,"l":250,"t":180,"r":350,"b":220},{"k":"none"}],"here":null}""")!!
        assertEquals(mapOf(JumpDirection.RIGHT to button, JumpDirection.DOWN to Jump.None), seen.near)
        assertNull(seen.here)
        assertNull(PageTargets.parseSurroundings("null"))
        for (answer in listOf("""{"k":"free"}""", "null", null, """{"k":"to"}""")) assertEquals(Jump.Free, PageTargets.parse(answer))
    }
}
