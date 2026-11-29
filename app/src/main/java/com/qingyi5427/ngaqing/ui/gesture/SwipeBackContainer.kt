package com.qingyi5427.ngaqing.ui.gesture

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qingyi5427.ngaqing.ui.NgaMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * 子页面统一返回容器。
 *
 * - 系统边缘返回：收集完整手势，仅在用户松手并提交后执行导航；取消时保持当前页。
 * - 内容区右滑：跨过阈值后也只在松手时返回，拖动中仅提供轻量反馈。
 * - 左侧 24dp 留给 Android 系统边缘手势，避免两套识别器争抢。
 */
@Composable
fun SwipeBackContainer(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentSwipeEnabled: Boolean = enabled,
    customGestureTopInset: Dp = 64.dp,
    content: @Composable () -> Unit
) {
    val latestBack by rememberUpdatedState(onBack)
    val density = LocalDensity.current
    val systemEdgeReservePx = with(density) { 24.dp.toPx() }
    val customGestureTopInsetPx = with(density) { customGestureTopInset.toPx() }
    val minimumCommitPx = with(density) { 88.dp.toPx() }
    val maxPreviewPx = with(density) { 56.dp.toPx() }
    val scope = rememberCoroutineScope()
    val motionScale = scope.coroutineContext[MotionDurationScale]
    var widthPx by remember { mutableFloatStateOf(0f) }
    var previewPx by remember { mutableFloatStateOf(0f) }
    var returnReady by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    PredictiveBackHandler(enabled = enabled) { progress ->
        settleJob?.cancel()
        previewPx = 0f
        returnReady = false
        try {
            progress.collect { /* 不提前切换页面，等待系统确认提交。 */ }
            latestBack()
        } catch (_: CancellationException) {
            // 用户把手势划回去：保留当前页面。
        }
    }
    val effectiveContentSwipeEnabled = enabled && contentSwipeEnabled
    LaunchedEffect(effectiveContentSwipeEnabled, density, customGestureTopInset) {
        settleJob?.cancel()
        previewPx = 0f
        returnReady = false
    }
    val gestureModifier = if (effectiveContentSwipeEnabled) {
        Modifier.pointerInput(systemEdgeReservePx, customGestureTopInsetPx, minimumCommitPx, maxPreviewPx) {
            val resistance = 0.24f
            var rawDragPx = 0f
            var previousPreviewPx = 0f

            fun finish(commit: Boolean) {
                val scale = motionScale?.scaleFactor ?: 1f
                if (scale == 0f) {
                    previewPx = 0f
                    returnReady = false
                    if (commit) latestBack()
                    return
                }
                val endpoint = if (commit) maxPreviewPx else 0f
                settleJob = scope.launch {
                    if (previewPx != endpoint) {
                        Animatable(previewPx).animateTo(endpoint, tween(NgaMotion.StateMillis)) {
                            previewPx = value
                        }
                    }
                    if (commit) {
                        // Hold the current offset through the NavHost exit.
                        latestBack()
                        delay((NgaMotion.NavigationMillis * scale).toLong())
                    }
                    // A host may decline to navigate, for example while publishing.
                    previewPx = 0f
                    returnReady = false
                }
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (returnReady && settleJob?.isActive == true) {
                    settleJob?.cancel()
                    returnReady = false
                    finish(commit = false)
                }
                if (down.position.x < systemEdgeReservePx || down.position.y < customGestureTopInsetPx) {
                    return@awaitEachGesture
                }

                fun dragBy(amount: Float) {
                    rawDragPx = (rawDragPx + amount).coerceAtLeast(-previousPreviewPx / resistance)
                    returnReady = rawDragPx >= max(minimumCommitPx, widthPx * 0.18f)
                    previewPx = if (motionScale?.scaleFactor == 0f) 0f
                    else (previousPreviewPx + rawDragPx * resistance).coerceIn(0f, maxPreviewPx)
                }

                val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                    if (overSlop > 0f || previewPx > 0f) {
                        settleJob?.cancel()
                        previousPreviewPx = previewPx
                        rawDragPx = 0f
                        dragBy(overSlop)
                        change.consume()
                    }
                } ?: return@awaitEachGesture
                val ended = horizontalDrag(dragStart.id) { change ->
                    dragBy(change.positionChange().x)
                    change.consume()
                }
                finish(commit = ended && returnReady)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier.fillMaxSize()
            .onSizeChanged { widthPx = it.width.toFloat() }
            .then(gestureModifier)
    ) {
        val translatedContent = if (effectiveContentSwipeEnabled) {
            Modifier.graphicsLayer { translationX = previewPx }
        } else {
            // AndroidView（尤其 WebView）不应长期包在额外 graphicsLayer 中，
            // 否则滚动时会多一层纹理合成。
            Modifier
        }
        Box(Modifier.fillMaxSize().then(translatedContent)) {
            content()
        }

        if (effectiveContentSwipeEnabled && (previewPx > 0f || returnReady)) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(40.dp)
                    .graphicsLayer { alpha = 0.35f + (previewPx / maxPreviewPx) * 0.65f }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (returnReady) "松手返回" else null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
