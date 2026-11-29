package com.qingyi5427.ngaqing.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/** Compose takes these durations from the system animation scale, including zero. */
internal object NgaMotion {
    const val StateMillis = 120
    const val NavigationMillis = 180
    val overlayEnter = fadeIn(tween(StateMillis)) + slideInVertically(tween(StateMillis)) { it / 4 }
    val overlayExit = fadeOut(tween(StateMillis)) + slideOutVertically(tween(StateMillis)) { it / 4 }
}

/** Fade in newly loaded content while keeping only the current state in the semantics tree. */
@Composable
internal fun rememberLoadedContentAlpha(loaded: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (loaded) 1f else 0.76f,
        animationSpec = tween(NgaMotion.StateMillis),
        label = "Loaded content"
    )

/** Fade an opaque surface by tinting its pixels. No intermediate texture is needed. */
internal fun Modifier.loadedSurfaceFade(alpha: State<Float>, surface: Color): Modifier =
    drawWithContent {
        drawContent()
        val tint = 1f - alpha.value
        if (tint > 0f) drawRect(surface.copy(alpha = tint))
    }

/** Nearby jumps give directional feedback. Long jumps and reduced motion snap to the anchor. */
internal suspend fun LazyListState.scrollToItemWithMotion(index: Int) {
    val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val visibleCount = layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
    if (scale == 0f || abs(index - firstVisibleItemIndex) > visibleCount * 2) {
        scrollToItem(index)
    } else {
        animateScrollToItem(index)
    }
}
