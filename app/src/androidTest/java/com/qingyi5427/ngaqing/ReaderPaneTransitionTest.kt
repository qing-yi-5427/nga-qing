package com.qingyi5427.ngaqing

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.qingyi5427.ngaqing.ui.PostRouteContent
import com.qingyi5427.ngaqing.ui.ThreadRoutePanes
import com.qingyi5427.ngaqing.ui.adaptive.FoldBounds
import com.qingyi5427.ngaqing.ui.adaptive.FoldGeometry
import com.qingyi5427.ngaqing.ui.adaptive.calculatePaneLayout
import com.qingyi5427.ngaqing.ui.resolvePostRouteLayout
import com.qingyi5427.ngaqing.ui.theme.NgaQingTheme
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderPaneTransitionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun topicListKeepsItsAnchorAcrossWindowWidths() {
        val width = mutableFloatStateOf(986f)
        compose.setContent {
            Viewport(width.floatValue) {
                ThreadRoutePanes(calculatePaneLayout(width.floatValue, 698f, null)) {
                    Rows("topics")
                }
            }
        }

        compose.onNodeWithTag("topics").performScrollToIndex(20)
        compose.onNodeWithTag("topics-20").assertIsDisplayed()
        compose.onNodeWithTag("thread-empty-reader").assertIsDisplayed()

        compose.runOnIdle { width.floatValue = 394f }
        compose.onNodeWithTag("thread-empty-reader").assertDoesNotExist()
        compose.onNodeWithTag("topics-20").assertIsDisplayed()

        compose.runOnIdle { width.floatValue = 986f }
        compose.onNodeWithTag("thread-empty-reader").assertIsDisplayed()
        compose.onNodeWithTag("topics-20").assertIsDisplayed()
    }

    @Test fun readerKeepsItsAnchorAcrossDividerFocusAndFoldChanges() {
        val width = mutableFloatStateOf(986f)
        val listWidth = mutableFloatStateOf(294f)
        val focus = mutableStateOf(false)
        val fold = mutableStateOf<FoldGeometry?>(null)
        compose.setContent {
            Viewport(width.floatValue) {
                val panes = calculatePaneLayout(width.floatValue, 698f, fold.value,
                    preferredListWidth = listWidth.floatValue)
                PostRouteContent(
                    panes, resolvePostRouteLayout(panes, hasThreadSource = true, focusMode = focus.value),
                    readerPaneWidth = listWidth.floatValue,
                    onReaderPaneWidthChange = { listWidth.floatValue = it },
                    threadList = { Rows("topics") },
                    post = { Rows("article") }
                )
            }
        }

        compose.onNodeWithTag("article").performScrollToIndex(20)
        compose.onNodeWithTag("reader-pane-divider").performTouchInput {
            swipe(center, center + Offset(this.width * 2f, 0f), durationMillis = 420)
        }
        compose.runOnIdle { assertTrue(listWidth.floatValue in 335f..370f) }
        compose.onNodeWithTag("article-20").assertIsDisplayed()

        compose.runOnIdle { focus.value = true }
        compose.onNodeWithTag("topics").assertDoesNotExist()
        compose.onNodeWithTag("article-20").assertIsDisplayed()

        compose.runOnIdle { width.floatValue = 394f }
        compose.onNodeWithTag("article-20").assertIsDisplayed()
        compose.runOnIdle {
            width.floatValue = 840f
            focus.value = false
            fold.value = FoldGeometry(FoldBounds(417f, 0f, 423f, 698f),
                vertical = true, separating = true)
        }
        compose.onNodeWithTag("reader-pane-divider").assertDoesNotExist()
        compose.onNodeWithTag("topics").assertIsDisplayed()
        compose.onNodeWithTag("article-20").assertIsDisplayed()
        val articleLeft = compose.onNodeWithTag("article").getUnclippedBoundsInRoot().left
        compose.runOnIdle { focus.value = true }
        compose.onNodeWithTag("topics").assertDoesNotExist()
        compose.onNodeWithTag("article-20").assertIsDisplayed()
        assertEquals(articleLeft, compose.onNodeWithTag("article").getUnclippedBoundsInRoot().left)
    }

    @Composable
    private fun Viewport(width: Float, content: @Composable () -> Unit) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Model both window widths on the same emulator without changing its display settings.
            val scale = minOf(maxWidth.value / 986f, maxHeight.value / 698f)
            val density = Density(LocalDensity.current.density * scale, fontScale = 1f)
            CompositionLocalProvider(LocalDensity provides density) {
                NgaQingTheme(themeMode = "light") {
                    Box(Modifier.width(width.dp).height(698.dp)) { content() }
                }
            }
        }
    }

    @Composable
    private fun Rows(tag: String) {
        val state = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().testTag(tag), state = state) {
            items(80, key = { it }) { index ->
                Text("Row $index", Modifier.height(60.dp).testTag("$tag-$index"))
            }
        }
    }
}
