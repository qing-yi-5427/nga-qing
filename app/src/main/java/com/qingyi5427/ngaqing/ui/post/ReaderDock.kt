package com.qingyi5427.ngaqing.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ReaderDock(
    stage: ReaderDockStage,
    replyCount: Int,
    isFavorite: Boolean,
    onlyAuthor: Boolean,
    onExpand: () -> Unit,
    onFavorite: () -> Unit,
    onJump: () -> Unit,
    onOnlyAuthor: () -> Unit,
    onReply: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onInteraction: () -> Unit,
    onPressChanged: (Boolean) -> Unit = {},
    availableWidthDp: Float,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val largeText = LocalDensity.current.fontScale >= 1.5f
    val currentPressChanged = rememberUpdatedState(onPressChanged)
    val interacted: (() -> Unit) -> (() -> Unit) = { action ->
        { onInteraction(); action() }
    }
    val interactionModifier = if (!interactive) {
        modifier.semantics { hideFromAccessibility() }
    } else {
        modifier
            .testTag("post-quick-actions")
            .onFocusChanged { onFocusChanged(it.hasFocus) }
            .focusGroup()
            .onKeyEvent { onInteraction(); false }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    currentPressChanged.value(true)
                    try {
                        waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    } finally {
                        currentPressChanged.value(false)
                    }
                }
            }
    }
    if (stage == ReaderDockStage.PEEK) {
        Box(interactionModifier) {
            Box(
                modifier = Modifier.height(48.dp)
                    .clickable(enabled = interactive, onClick = interacted(onExpand))
                    .semantics {
                        contentDescription = "展开阅读操作，${replyCount.coerceAtLeast(0)} 条回复"
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 9.dp
                ) {
                    Row(
                        modifier = Modifier.height(40.dp).padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Text("回复 ${replyCount.coerceAtLeast(0)}", style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Filled.ExpandLess, null, Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    } else if (stage == ReaderDockStage.EXPANDED) {
        Surface(
            modifier = interactionModifier,
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 9.dp
        ) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                maxItemsInEachRow = if (availableWidthDp < 310f || (largeText && availableWidthDp < 365f)) 2 else 4,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.Center
            ) {
                IconButton(enabled = interactive, onClick = interacted(onFavorite), modifier = Modifier.size(48.dp)) {
                    Icon(if (isFavorite) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp))
                }
                IconButton(enabled = interactive, onClick = interacted(onJump), modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.SwapVert, contentDescription = "跳转楼层", Modifier.size(20.dp))
                }
                IconButton(enabled = interactive, onClick = interacted(onOnlyAuthor), modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.PersonSearch,
                        contentDescription = if (onlyAuthor) "查看全部回复" else "只看楼主",
                        tint = if (onlyAuthor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp))
                }
                Surface(
                    enabled = interactive,
                    onClick = interacted(onReply),
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Row(Modifier.padding(horizontal = if (largeText) 8.dp else 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Reply, null, Modifier.size(18.dp))
                        Text("写回复", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
