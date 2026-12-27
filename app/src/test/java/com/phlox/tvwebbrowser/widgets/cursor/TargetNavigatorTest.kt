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
    private val answers = ArrayList<(Jump) -> Unit>()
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
        layout.targetFinder = TargetFinder { direction, _, _, _, onResult ->
            asked += direction
            answers += onResult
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
    fun overAFrameOfAnotherSiteAHeldKeyMovesTheCursorUntilItIsLetGo() {
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        answers[0](Jump.Free)
        pass(320)
        val x = cursor.cursorPosition.x
        assertTrue(x > 100f)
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
        for (answer in listOf("""{"k":"free"}""", "null", null, """{"k":"to"}""")) assertEquals(Jump.Free, PageTargets.parse(answer))
    }
}
