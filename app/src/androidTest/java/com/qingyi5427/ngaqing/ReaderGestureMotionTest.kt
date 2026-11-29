package com.qingyi5427.ngaqing

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer
import com.qingyi5427.ngaqing.ui.post.ZoomableImageOverlay
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class ReaderGestureMotionTest {
    private val scale = object : MotionDurationScale {
        override var scaleFactor = 1f
    }
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>(effectContext = scale)
    private var imageFile: File? = null
    private var returns = 0

    @After fun removeImage() {
        imageFile?.delete()
    }

    @Test fun swipeStartsReturnFromFingerOffsetAndCanBeInterrupted() {
        renderSwipe()
        val initial = leftGap()
        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .37f, height * .33f))
        }
        val held = leftGap()
        assertTrue(held > initial)
        fixture().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(48)
        val settling = leftGap()
        assertTrue(settling in (initial + 1)..held)
        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .32f, height * .33f))
        }
        assertTrue(leftGap() >= settling)
        fixture().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(200)
        assertEquals(initial, leftGap())
        compose.runOnIdle { assertEquals(0, returns) }

        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .66f, height * .33f))
            up()
        }
        val released = leftGap()
        assertTrue(released > initial)
        compose.runOnIdle { assertEquals(0, returns) }
        compose.mainClock.advanceTimeBy(160)
        assertTrue(leftGap() >= released)
        compose.runOnIdle { assertEquals(1, returns) }
    }

    @Test fun swipeReducedMotionSkipsDisplacementAndSettle() {
        scale.scaleFactor = 0f
        renderSwipe()
        val initial = leftGap()
        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .66f, height * .33f))
        }
        assertEquals(initial, leftGap())
        fixture().performTouchInput { cancel() }
        compose.runOnIdle { assertEquals(0, returns) }
        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .66f, height * .33f))
            up()
        }
        compose.runOnIdle { assertEquals(1, returns) }
        assertEquals(initial, leftGap())
    }

    @Test fun newTouchCancelsUncommittedReturn() {
        renderSwipe()
        val initial = leftGap()
        fixture().performTouchInput {
            down(Offset(width * .23f, height * .33f))
            moveTo(Offset(width * .66f, height * .33f))
            up()
        }
        assertTrue(leftGap() > initial)
        fixture().performTouchInput {
            down(Offset(width * .58f, height * .14f))
            up()
        }
        compose.mainClock.advanceTimeBy(200)
        compose.runOnIdle { assertEquals(0, returns) }
        assertEquals(initial, leftGap())
    }

    @Test fun doubleTapKeepsImagePointAndPanningStopsAtImageEdges() {
        renderImage()
        val point = .39f
        val beside = .49f
        assertEquals(Color.Red.toArgb(), pixel(point))
        assertEquals(Color.Blue.toArgb(), pixel(beside))
        doubleTap(point)
        compose.mainClock.advanceTimeBy(180)
        assertEquals(Color.Red.toArgb(), pixel(point))
        assertEquals(Color.Red.toArgb(), pixel(beside))
        repeat(4) {
            fixture().performTouchInput {
                down(Offset(width * .7f, height * .55f))
                moveTo(Offset(width * .09f, height * .92f))
                up()
            }
        }
        compose.mainClock.advanceTimeByFrame()
        assertNotEquals(Color.Black.toArgb(), pixel(.96f, .09f))
        doubleTap(point)
        compose.mainClock.advanceTimeBy(180)
        assertEquals(Color.Red.toArgb(), pixel(point))
        assertEquals(Color.Blue.toArgb(), pixel(beside))
    }

    @Test fun pinchInterruptsDoubleTapAndReducedMotionZoomSnaps() {
        renderImage()
        doubleTap(.39f)
        compose.mainClock.advanceTimeBy(48)
        fixture().performTouchInput {
            down(0, Offset(width * .3f, height * .52f))
            down(1, Offset(width * .7f, height * .52f))
            updatePointerTo(0, Offset(width * .48f, height * .52f))
            updatePointerTo(1, Offset(width * .52f, height * .52f))
            move()
            up(1)
            up(0)
        }
        compose.mainClock.advanceTimeBy(180)
        assertEquals(Color.Blue.toArgb(), pixel(.49f))

        scale.scaleFactor = 0f
        doubleTap(.39f)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(Color.Red.toArgb(), pixel(.49f))
        doubleTap(.39f)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(Color.Blue.toArgb(), pixel(.49f))
    }

    @Test fun oneFingerPanInterruptsAnInFlightZoom() {
        renderImage()
        val beforeZoom = middleRow()
        doubleTap(.39f)
        compose.mainClock.advanceTimeBy(64)
        val duringZoom = middleRow()
        assertNotEquals(beforeZoom, duringZoom)
        fixture().performTouchInput {
            down(Offset(width * .5f, height * .56f))
            moveTo(Offset(width * .63f, height * .56f))
            up()
        }
        compose.mainClock.advanceTimeByFrame()
        val afterPan = middleRow()
        assertNotEquals(duringZoom, afterPan)
        compose.mainClock.advanceTimeBy(200)
        assertEquals(afterPan, middleRow())
    }

    private fun renderSwipe() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(320.dp).background(Color.Blue).testTag("fixture")) {
                    SwipeBackContainer(onBack = { returns++ }) {
                        Box(Modifier.fillMaxSize().background(Color.Red))
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun renderImage() {
        val file = File.createTempFile("zoom-gesture-", ".png", compose.activity.cacheDir)
        imageFile = file
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.Blue.toArgb())
        for (x in 42..58) for (y in 0 until bitmap.height) bitmap.setPixel(x, y, Color.Red.toArgb())
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(240.dp).testTag("fixture")) {
                    ZoomableImageOverlay(file.toURI().toString(), onClose = {})
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) { pixel(.49f) == Color.Blue.toArgb() }
        compose.mainClock.autoAdvance = false
    }

    private fun fixture() = compose.onNodeWithTag("fixture")

    private fun leftGap(): Int {
        val pixels = fixture().captureToImage().toPixelMap()
        val y = pixels.height / 4
        return (0 until pixels.width).first { pixels[it, y].toArgb() == Color.Red.toArgb() }
    }

    private fun pixel(x: Float, y: Float = .55f): Int {
        val pixels = fixture().captureToImage().toPixelMap()
        return pixels[(pixels.width * x).toInt(), (pixels.height * y).toInt()].toArgb()
    }

    private fun middleRow(): List<Int> {
        val pixels = fixture().captureToImage().toPixelMap()
        return (0 until pixels.width).map { pixels[it, pixels.height / 2].toArgb() }
    }

    private fun doubleTap(x: Float) {
        fixture().performTouchInput {
            val point = Offset(width * x, height * .55f)
            down(point)
            up()
            advanceEventTime(80)
            down(point)
            up()
        }
    }
}
