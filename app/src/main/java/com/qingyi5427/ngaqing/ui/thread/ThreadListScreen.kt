package com.qingyi5427.ngaqing.ui.thread

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.NgaMotion
import com.qingyi5427.ngaqing.ui.loadedSurfaceFade
import com.qingyi5427.ngaqing.ui.rememberLoadedContentAlpha
import com.qingyi5427.ngaqing.ui.scrollToItemWithMotion
import com.qingyi5427.ngaqing.ui.adaptive.LocalV8LayoutPolicy
import androidx.compose.ui.unit.sp
import com.qingyi5427.ngaqing.ui.board.boardIdentityKey
import com.qingyi5427.ngaqing.ui.board.favoriteBoardKey
import com.qingyi5427.ngaqing.ui.chrome.AppBottomBar
import com.qingyi5427.ngaqing.ui.design.NgaDimensions
import com.qingyi5427.ngaqing.ui.design.NgaStatePanel
import com.qingyi5427.ngaqing.ui.root.RootViewModel
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer
import com.qingyi5427.ngaqing.ui.util.formatRelative
import com.qingyi5427.ngaqing.ui.util.formatAuthorName
import com.qingyi5427.ngaqing.ui.util.stripHtml
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class HeaderScrollStep(val hiddenFraction: Float, val consumedY: Float)

/** Consume exactly the distance traveled by the full-height header, leaving the rest to the list. */
internal fun consumeHeaderScroll(availableY: Float, headerHeightPx: Int, hiddenFraction: Float): HeaderScrollStep {
    if (headerHeightPx <= 0) return HeaderScrollStep(hiddenFraction, 0f)
    val oldHidden = hiddenFraction.coerceIn(0f, 1f) * headerHeightPx
    val newHidden = (oldHidden - availableY).coerceIn(0f, headerHeightPx.toFloat())
    return HeaderScrollStep(newHidden / headerHeightPx, oldHidden - newHidden)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ThreadListScreen(
    nav: NavHostController,
    viewModel: ThreadListViewModel = hiltViewModel(),
    root: RootViewModel = hiltViewModel(),
    selectedTid: String? = null,
    onOpenPost: (String) -> Unit = { nav.navigate(Routes.postRoute(it)) },
    onOpenBoard: (Board) -> Unit = { nav.navigate(Routes.threadRoute(it.fid, it.name, it.stid)) },
    onShowBoards: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val refreshError = (state as? ThreadUiState.Success)?.refreshError
    LaunchedEffect(refreshError) {
        if (refreshError != null) {
            Toast.makeText(context, refreshError, Toast.LENGTH_SHORT).show()
            viewModel.dismissRefreshError()
        }
    }
    val blockedUsers by root.blacklistUsers.collectAsStateWithLifecycle(emptySet())
    val blockedKeywords by root.blacklistKeywords.collectAsStateWithLifecycle(emptySet())
    val subBoards by viewModel.subBoards.collectAsStateWithLifecycle()
    val recommendedOnly by viewModel.recommendedOnly.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isFavoriteBoard by viewModel.isFavoriteBoard.collectAsStateWithLifecycle()
    val headerHiddenFraction by viewModel.headerHiddenFraction.collectAsStateWithLifecycle()
    val boardInToolbar by remember(viewModel) { derivedStateOf { headerHiddenFraction >= 0.44f } }
    val visitedTids by viewModel.visitedTids.collectAsStateWithLifecycle()
    val boardName = remember(viewModel.name) { stripHtml(viewModel.name) }
    // The same list appears in its own destination and beside a post. The ViewModel's
    // SavedStateHandle is the single scroll source, avoiding two stale saveable snapshots.
    val listState = remember(viewModel) {
        LazyListState(viewModel.initialScrollIndex, viewModel.initialScrollOffset)
    }
    var headerHeightPx by remember(viewModel) { mutableIntStateOf(0) }
    val headerDragState = rememberScrollableState { 0f }
    val headerScrollConnection = remember(viewModel) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (headerHeightPx <= 0 || abs(available.y) <= abs(available.x)) return Offset.Zero
                val step = consumeHeaderScroll(available.y, headerHeightPx, viewModel.headerHiddenFraction.value)
                if (step.consumedY == 0f) return Offset.Zero
                viewModel.setHeaderHiddenFraction(step.hiddenFraction)
                // The tools consume exactly their travel, so the first list row moves
                // once at the finger's speed instead of scrolling twice.
                return Offset(0f, step.consumedY)
            }
        }
    }
    val scope = rememberCoroutineScope()
    var sortMenuOpen by remember { mutableStateOf(false) }
    var topMenuOpen by remember { mutableStateOf(false) }

    val canPrefetch = (state as? ThreadUiState.Success)?.let {
        it.page < it.totalPages && it.loadError == null && !isRefreshing
    } == true
    LaunchedEffect(listState, canPrefetch) {
        if (!canPrefetch) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            total > 0 && info.visibleItemsInfo.size < total &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= total - 5
        }.collect { nearEnd ->
            if (nearEnd) viewModel.loadMore()
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            if (listState.isScrollInProgress) null
            else listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { position ->
                if (position != null) viewModel.saveScrollPosition(position.first, position.second)
            }
    }

    DisposableEffect(listState) {
        onDispose {
            viewModel.saveScrollPosition(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // The unselected wide-screen THREADS destination also lives in the list pane.
    // Use this composable's measured width, rather than the outer window width.
    val alongsideReader = selectedTid != null ||
        (LocalV8LayoutPolicy.current.readerTwoPane && maxWidth < 400.dp)
    SwipeBackContainer(
        onBack = { nav.popBackStack() },
        customGestureTopInset = 120.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .statusBarsPadding()
                .navigationBarsPadding()
                .clipToBounds()
        ) {
            Row(
                Modifier.fillMaxWidth().testTag("thread-top-bar")
                    .background(MaterialTheme.colorScheme.background)
                    .heightIn(min = 64.dp)
                    .padding(start = if (alongsideReader) 16.dp else 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).clickable {
                        viewModel.setHeaderHiddenFraction(0f)
                        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                            scope.launch { listState.scrollToItemWithMotion(0) }
                        }
                        if (onShowBoards != null) onShowBoards()
                        else if (headerHiddenFraction == 0f) nav.popBackStack()
                    }.heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = if (onShowBoards != null) "打开版块目录" else "返回版块目录"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp).clearAndSetSemantics { },
                        color = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Q.", fontSize = with(LocalDensity.current) { 18.dp.toSp() }, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(if (boardInToolbar) boardName else "版块目录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Filled.KeyboardArrowDown, null,
                        Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { nav.navigate(Routes.newTopicRoute(viewModel.fid, viewModel.name, viewModel.stid)) },
                    modifier = Modifier.size(48.dp)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Edit, contentDescription = "发主题", Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { topMenuOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.MoreHoriz, contentDescription = "版块更多操作",
                            modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = topMenuOpen, onDismissRequest = { topMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isFavoriteBoard) "取消收藏版块" else "收藏版块") },
                            leadingIcon = { Icon(if (isFavoriteBoard) Icons.Filled.Star else Icons.Filled.StarBorder, null) },
                            onClick = { topMenuOpen = false; viewModel.toggleFavoriteBoard() }
                        )
                        DropdownMenuItem(text = { Text("刷新主题") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            onClick = {
                                topMenuOpen = false
                                viewModel.refresh()
                            })
                        DropdownMenuItem(text = { Text("返回") },
                            onClick = { topMenuOpen = false; nav.popBackStack() })
                    }
                }
            }
            Layout(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .nestedScroll(headerScrollConnection)
                    .clipToBounds(),
                content = {
                Column(
                    Modifier.onSizeChanged { headerHeightPx = it.height }
                        // The tools remain a drag surface when a short window leaves
                        // little or no list viewport. The parent consumes the same travel.
                    .scrollable(headerDragState, Orientation.Vertical)
                        .testTag("thread-header")
                ) {
                    ForumLevelNavigation(
                        boardName = boardName,
                        alongsideReader = alongsideReader,
                        subBoards = subBoards,
                        selectedBoardKey = boardIdentityKey(viewModel.fid, viewModel.stid),
                        recommendedOnly = recommendedOnly,
                        sort = sort,
                        sortMenuOpen = sortMenuOpen,
                        onSortMenuChange = { sortMenuOpen = it },
                        onSortChange = { newSort ->
                            if (recommendedOnly || sort != newSort) {
                                viewModel.setSort(newSort)
                                viewModel.resetScrollPosition()
                                scope.launch { listState.scrollToItem(0) }
                            }
                        },
                        onSearch = {
                            nav.navigate(Routes.searchRoute(viewModel.fid, viewModel.stid, boardName))
                        },
                        onRecommendedChange = { enabled ->
                            if (enabled != recommendedOnly) {
                                viewModel.setRecommendedOnly(enabled)
                                viewModel.resetScrollPosition()
                                scope.launch { listState.scrollToItem(0) }
                            }
                        },
                        onOpenBoard = { board ->
                            onOpenBoard(board)
                        }
                    )
                }
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.testTag("thread-list-viewport")
            ) {
                val loadedAlpha = rememberLoadedContentAlpha(state is ThreadUiState.Success)
                when (val current = state) {
                    is ThreadUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is ThreadUiState.Error -> {
                        if (current.msg.contains("HTTP 403", ignoreCase = true)) {
                            val session by root.authSession.collectAsStateWithLifecycle()
                            val guest = session?.uid?.isBlank() == true
                            NgaStatePanel(
                                title = "暂时无法访问这个版块",
                                description = if (guest) "部分版块需要登录或特定权限，也可以稍后重试。"
                                    else "请确认当前账号有访问权限，或稍后重试。",
                                actionLabel = if (guest) "登录 NGA" else "重试",
                                onAction = if (guest) ({ nav.navigate(Routes.LOGIN) }) else viewModel::loadInitial,
                                secondaryLabel = if (guest) "重试" else null,
                                onSecondary = viewModel::loadInitial
                            )
                        } else LoadError(current.msg, viewModel::loadInitial)
                    }
                    is ThreadUiState.Success -> {
                        val filtered = remember(current.threads, blockedUsers, blockedKeywords) {
                            if (blockedUsers.isEmpty() && blockedKeywords.isEmpty()) return@remember current.threads
                            current.threads.filterNot { thread ->
                                blockedUsers.contains(thread.author) ||
                                    blockedKeywords.any { thread.subject.contains(it, ignoreCase = true) }
                            }
                        }
                        if (filtered.isEmpty()) {
                            val more = current.page < current.totalPages
                            val busy = isRefreshing || current.isLoadingMore
                            NgaStatePanel(
                                title = if (current.threads.isEmpty()) "暂无主题" else "已隐藏本页全部主题",
                                description = when {
                                    current.isLoadingMore -> "正在加载下一页…"
                                    current.loadError != null -> current.loadError
                                    current.threads.isNotEmpty() -> "可在设置中调整屏蔽的用户或关键词。"
                                    else -> "没有符合当前条件的主题。可切换筛选或下拉刷新。"
                                },
                                actionLabel = when {
                                    busy -> null
                                    current.loadError != null -> "重试加载下一页"
                                    more -> "加载下一页"
                                    else -> "刷新"
                                },
                                onAction = if (more) viewModel::retryMore else viewModel::refresh
                            )
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
                                    .loadedSurfaceFade(loadedAlpha, MaterialTheme.colorScheme.surface)
                                    .testTag("thread-lazy-list"),
                                state = listState,
                                contentPadding = PaddingValues(bottom = if (alongsideReader) 12.dp else 96.dp)
                            ) {
                                if (current.fromCache) {
                                    item(key = "offline-banner", contentType = "offline-banner") {
                                        Text(
                                            "当前显示离线缓存 · 下拉刷新可重试",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                                // Stable IDs keep the currently visible topic and pixel offset
                                // during a head refresh, even if the user scrolled while it ran.
                                items(filtered, key = { it.tid }, contentType = { "thread-row" }) { thread ->
                                    ThreadRow(
                                        thread,
                                        isVisited = thread.tid in visitedTids,
                                        selected = thread.tid == selectedTid,
                                        compactPane = alongsideReader
                                    ) {
                                        viewModel.saveScrollPosition(
                                            listState.firstVisibleItemIndex,
                                            listState.firstVisibleItemScrollOffset
                                        )
                                        onOpenPost(thread.tid)
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(start = if (alongsideReader) 16.dp else 20.dp)
                                    )
                                }
                                when {
                                    current.isLoadingMore -> item {
                                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                        }
                                    }
                                    current.loadError != null -> item {
                                        Column(
                                            Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(current.loadError, color = MaterialTheme.colorScheme.error)
                                            TextButton(onClick = viewModel::retryMore) { Text("重试") }
                                        }
                                    }
                                    current.page >= current.totalPages -> item {
                                        Text(
                                            "已经到底了",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth().padding(20.dp)
                                        )
                                    }
                                    else -> item(key = "load-next", contentType = "pagination") {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            TextButton(onClick = viewModel::loadMore, enabled = !isRefreshing) {
                                                Text("加载下一页（${current.page}/${current.totalPages}）")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        ) { children, constraints ->
            val header = children[0].measure(
                constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
            )
            // Keep list constraints stable during a drag. Only placement follows each pixel.
            // Use the exact viewport when idle or near the tail, where a larger measurement
            // could move the anchored item upwards to fill space below the last row.
            val moving = listState.isScrollInProgress || headerDragState.isScrollInProgress
            val fullHeight = constraints.maxHeight
            val hasRoom = moving && blockedUsers.isEmpty() && blockedKeywords.isEmpty() &&
                canTranslateThreadList(
                    (state as? ThreadUiState.Success)?.threads?.size ?: 0,
                    listState.firstVisibleItemIndex, fullHeight, NgaDimensions.minimumTouch.roundToPx()
                )
            val viewportHeight = if (hasRoom) fullHeight else {
                val hidden = (header.height * headerHiddenFraction).roundToInt().coerceIn(0, header.height)
                (fullHeight - header.height + hidden).coerceAtLeast(0)
            }
            val list = children[1].measure(Constraints.fixed(constraints.maxWidth, viewportHeight))
            layout(constraints.maxWidth, constraints.maxHeight) {
                val hidden = (header.height * headerHiddenFraction).roundToInt().coerceIn(0, header.height)
                header.place(0, -hidden)
                list.place(0, header.height - hidden)
            }
        }
        }
    }
    if (!alongsideReader) {
        Box(Modifier.align(Alignment.BottomCenter)) {
            AppBottomBar(nav, currentRoute = Routes.THREADS, selectedRoute = Routes.BOARDS)
        }
    }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ForumLevelNavigation(
    boardName: String,
    alongsideReader: Boolean,
    subBoards: List<Board>,
    selectedBoardKey: String,
    recommendedOnly: Boolean,
    sort: ThreadSort,
    sortMenuOpen: Boolean,
    onSortMenuChange: (Boolean) -> Unit,
    onSortChange: (ThreadSort) -> Unit,
    onSearch: () -> Unit,
    onRecommendedChange: (Boolean) -> Unit,
    onOpenBoard: (Board) -> Unit
) {
    var boardSheetOpen by remember { mutableStateOf(false) }
    val sidePadding = if (alongsideReader) 16.dp else 20.dp
    val comfort = LocalV8LayoutPolicy.current.mediumComfortTypography && !alongsideReader
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = sidePadding, end = sidePadding,
                top = if (alongsideReader) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(boardName, fontSize = if (alongsideReader) 24.sp else if (comfort) 34.sp else 29.sp,
                lineHeight = if (alongsideReader) 29.sp else if (comfort) 42.sp else 35.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() })
            if (subBoards.isNotEmpty()) {
                TextButton(onClick = { boardSheetOpen = true },
                    modifier = Modifier.heightIn(min = NgaDimensions.minimumTouch)) {
                    Text("子版块", maxLines = 1)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = sidePadding)
                .padding(top = 12.dp, bottom = 6.dp)
                .heightIn(min = NgaDimensions.minimumTouch)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Button, onClick = onSearch)
                .semantics { contentDescription = "搜索本版" }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("搜索版内主题", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(start = sidePadding, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (alongsideReader) 2.dp else 6.dp)
        ) {
            ForumTextTab(selected = !recommendedOnly && sort == ThreadSort.LAST_REPLY,
                onClick = { onSortChange(ThreadSort.LAST_REPLY) },
                label = "新回复", segmented = alongsideReader)
            ForumTextTab(selected = !recommendedOnly && sort == ThreadSort.POST_DATE,
                onClick = { onSortChange(ThreadSort.POST_DATE) },
                label = "新帖", segmented = alongsideReader)
            ForumTextTab(selected = recommendedOnly,
                onClick = { onRecommendedChange(true) }, label = "精华", segmented = alongsideReader)
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { onSortMenuChange(true) }, modifier = Modifier.size(NgaDimensions.minimumTouch)) {
                    Icon(Icons.Filled.FilterList, contentDescription = "排序选项", Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { onSortMenuChange(false) }) {
                    DropdownMenuItem(text = { Text("按最后回复排序") },
                        leadingIcon = { if (!recommendedOnly && sort == ThreadSort.LAST_REPLY) Icon(Icons.Filled.Check, null) },
                        onClick = { onSortMenuChange(false); onSortChange(ThreadSort.LAST_REPLY) })
                    DropdownMenuItem(text = { Text("按发帖时间排序") },
                        leadingIcon = { if (!recommendedOnly && sort == ThreadSort.POST_DATE) Icon(Icons.Filled.Check, null) },
                        onClick = { onSortMenuChange(false); onSortChange(ThreadSort.POST_DATE) })
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    if (boardSheetOpen) {
        ModalBottomSheet(onDismissRequest = { boardSheetOpen = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                Text(
                    "选择子版块",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                subBoards.forEach { board ->
                    val selected = favoriteBoardKey(board) == selectedBoardKey
                    Row(
                        Modifier.fillMaxWidth().semantics { this.selected = selected }
                            .clickable { boardSheetOpen = false; onOpenBoard(board) }
                            .heightIn(min = 56.dp)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            board.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForumTextTab(selected: Boolean, onClick: () -> Unit, label: String,
    segmented: Boolean = false) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.heightIn(min = NgaDimensions.minimumTouch).widthIn(min = NgaDimensions.minimumTouch)
            .drawBehind {
                if (selected && !segmented) {
                    drawRect(
                        color = accent,
                        topLeft = Offset(0f, size.height - 2.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())
                    )
                }
            }
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = RoundedCornerShape(if (segmented) 8.dp else 0.dp),
            color = if (segmented && selected) MaterialTheme.colorScheme.surface
                else androidx.compose.ui.graphics.Color.Transparent) {
            Text(label, fontSize = 14.sp, lineHeight = 20.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected && !segmented) MaterialTheme.colorScheme.primary
                    else if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = if (segmented && LocalDensity.current.fontScale < 1.3f) 8.dp else 0.dp,
                    vertical = if (segmented) 7.dp else 0.dp))
        }
    }
}

internal fun canTranslateThreadList(
    rowCount: Int, firstIndex: Int, viewportHeightPx: Int, minRowHeightPx: Int
): Boolean {
    // The current row can be clipped to the last pixel. Count only the rows below it.
    val fullRows = (rowCount - firstIndex - 1).coerceAtLeast(0)
    return fullRows.toLong() * minRowHeightPx > viewportHeightPx
}

@Composable
private fun ThreadRow(
    item: ThreadItem,
    isVisited: Boolean,
    selected: Boolean,
    compactPane: Boolean,
    onClick: () -> Unit
) {
    val rowBackground = if (compactPane) MaterialTheme.colorScheme.background
        else MaterialTheme.colorScheme.surface
    val comfortable = LocalV8LayoutPolicy.current.mediumComfortTypography && !compactPane
    val author = remember(item.author) { formatAuthorName(item.author) }
    val horizontal = if (compactPane) 16.dp else 20.dp
    val largeText = LocalDensity.current.fontScale >= 1.25f
    val time = formatRelative(item.lastPostDate)
    // Only the selected and departing selections need an animation, never the whole feed.
    var fading by remember(item.tid) { mutableStateOf(false) }
    val highlight = if (selected || fading) {
        val selection = remember(item.tid) { Animatable(0f) }
        val selectedBackground = MaterialTheme.colorScheme.primaryContainer
        val accent = MaterialTheme.colorScheme.primary
        LaunchedEffect(selected) {
            fading = true
            selection.animateTo(if (selected) 1f else 0f, tween(NgaMotion.StateMillis))
            if (!selected) fading = false
        }
        Modifier.drawBehind {
            val fraction = selection.value
            drawRect(lerp(rowBackground, selectedBackground, fraction))
            if (fraction > 0f) {
                drawRect(accent, alpha = fraction,
                    size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height))
            }
        }
    } else if (compactPane) Modifier.background(rowBackground) else Modifier
    Column(
        Modifier.fillMaxWidth().then(highlight)
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .heightIn(min = NgaDimensions.minimumTouch)
            .padding(horizontal = horizontal, vertical = if (compactPane) 13.dp else 15.dp)
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.recommend > 0) {
                Text("推荐", fontSize = 11.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(top = 1.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Text(item.subject.ifBlank { "（无标题）" },
                fontSize = if (compactPane) 14.sp else if (comfortable) 17.sp else 16.sp,
                lineHeight = if (compactPane) 21.sp else if (comfortable) 26.sp else 24.sp,
                fontWeight = if (isVisited) FontWeight.Normal else FontWeight.Medium,
                color = when {
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    isVisited -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = if (largeText) 3 else 2, overflow = TextOverflow.Ellipsis)
        }
        val muted = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // This monogram duplicates the adjacent author. Leave room for the name at large scales.
            if (!largeText) {
                Box(Modifier.size(if (compactPane) 20.dp else 22.dp)
                    .clearAndSetSemantics { }
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center) {
                    Text(author.take(Character.charCount(author.codePointAt(0))),
                        fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(author, fontSize = 12.sp, lineHeight = 18.sp, color = muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (!largeText && time.isNotEmpty()) {
                    Text("·", color = muted, fontSize = 12.sp, modifier = Modifier.clearAndSetSemantics { })
                    Text(time, fontSize = 12.sp, lineHeight = 18.sp, color = muted, maxLines = 1)
                }
            }
            Row(Modifier.clearAndSetSemantics { contentDescription = "回复 ${item.replies} 条" },
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null,
                    modifier = Modifier.size(16.dp), tint = muted)
                Text(item.replies.toString(), fontSize = 12.sp, lineHeight = 18.sp, color = muted)
            }
        }
        if (largeText && time.isNotEmpty()) {
            Text(time, fontSize = 12.sp, lineHeight = 18.sp, color = muted,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun LoadError(message: String, retry: () -> Unit) {
    NgaStatePanel("主题加载失败", message, "重试", retry)
}
