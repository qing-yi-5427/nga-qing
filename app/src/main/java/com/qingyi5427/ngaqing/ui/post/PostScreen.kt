package com.qingyi5427.ngaqing.ui.post

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.qingyi5427.ngaqing.data.model.Post
import com.qingyi5427.ngaqing.data.model.LEGACY_POST_PAGE_SIZE
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.ReadingDockMode
import com.qingyi5427.ngaqing.data.remote.NgaInterceptor
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.compose.DraftFeedback
import com.qingyi5427.ngaqing.ui.web.ADVANCED_REPLY_DRAFT
import com.qingyi5427.ngaqing.ui.web.RESUME_NATIVE_REPLY
import com.qingyi5427.ngaqing.ui.web.advancedReplyHandoff
import com.qingyi5427.ngaqing.ui.NgaMotion
import com.qingyi5427.ngaqing.ui.loadedSurfaceFade
import com.qingyi5427.ngaqing.ui.rememberLoadedContentAlpha
import com.qingyi5427.ngaqing.ui.scrollToItemWithMotion
import com.qingyi5427.ngaqing.ui.adaptive.LocalV8LayoutPolicy
import com.qingyi5427.ngaqing.ui.theme.LocalShowSignatures
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer
import com.qingyi5427.ngaqing.ui.root.RootViewModel
import com.qingyi5427.ngaqing.ui.util.formatAuthorName
import com.qingyi5427.ngaqing.ui.util.formatRelative
import com.qingyi5427.ngaqing.ui.util.stripHtml
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostScreen(
    nav: NavHostController,
    dark: Boolean,
    viewModel: PostViewModel = hiltViewModel(),
    root: RootViewModel = hiltViewModel(),
    isFocusMode: Boolean = false,
    onToggleFocus: (() -> Unit)? = null,
    onShowBoards: (() -> Unit)? = null,
    boardName: String? = null
) {
    val readingDockMode by root.readingDockMode.collectAsStateWithLifecycle()
    val readingTextScale by root.readingTextScale.collectAsStateWithLifecycle()
    PostScreenContent(nav, viewModel, dark, readingDockMode, readingTextScale,
        isFocusMode, onToggleFocus, onShowBoards, boardName)
}

/** Compatibility entry used by existing isolated render tests without a Hilt root VM. */
@Composable
fun PostScreen(nav: NavHostController, viewModel: PostViewModel, dark: Boolean) {
    PostScreenContent(nav, viewModel, dark, ReadingDockMode.AUTO, 1f, false, null, null, null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostScreenContent(
    nav: NavHostController,
    viewModel: PostViewModel,
    dark: Boolean,
    readingDockMode: ReadingDockMode,
    readingTextScale: Float,
    isFocusMode: Boolean,
    onToggleFocus: (() -> Unit)?,
    onShowBoards: (() -> Unit)?,
    boardName: String?
) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()
    val subject by viewModel.subject.collectAsStateWithLifecycle()
    val fav by viewModel.isFavorite.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val refreshError by viewModel.refreshError.collectAsStateWithLifecycle()
    val notificationTargetMissing by viewModel.notificationTargetMissing.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val targetFloor by viewModel.targetFloor.collectAsStateWithLifecycle()
    val totalRows by viewModel.totalRows.collectAsStateWithLifecycle()
    val onlyAuthor by viewModel.onlyAuthor.collectAsStateWithLifecycle()
    val watching by viewModel.watching.collectAsStateWithLifecycle()
    val ngaDomain by viewModel.ngaDomain.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val viewerUrl = remember { mutableStateOf<String?>(null) }
    val webFallback = rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val dockState = rememberReaderDockState(viewModel.tid)
    val ctx = LocalContext.current
    val layoutPolicy = LocalV8LayoutPolicy.current
    val mediumReading = layoutPolicy.mediumComfortTypography
    val accessibilityManager = remember(ctx) {
        ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var touchExploration by remember(accessibilityManager) {
        mutableStateOf(accessibilityManager?.isTouchExplorationEnabled == true)
    }
    DisposableEffect(accessibilityManager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            touchExploration = enabled
        }
        accessibilityManager?.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibilityManager?.removeTouchExplorationStateChangeListener(listener) }
    }

    var replyOpen by rememberSaveable { mutableStateOf(viewModel.openDraftOnEntry) }
    val replyNavState = remember(nav, viewModel.tid) { nav.currentBackStackEntry?.savedStateHandle }
    LaunchedEffect(replyNavState) {
        val state = replyNavState ?: return@LaunchedEffect
        state.getStateFlow(RESUME_NATIVE_REPLY, false).collect { resume ->
            if (resume) {
                state[RESUME_NATIVE_REPLY] = false
                replyOpen = true
            }
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var dockHasFocus by remember { mutableStateOf(false) }
    var dockPressed by remember { mutableStateOf(false) }
    var openFloorMenuPid by remember { mutableStateOf<String?>(null) }
    var jumpOpen by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    var pagePickerOpen by remember { mutableStateOf(false) }
    var pageText by remember { mutableStateOf("") }
    var pendingFavoriteRemoval by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var pendingFavoriteCreation by remember { mutableStateOf(false) }
    val replyResult by viewModel.replyResult.collectAsStateWithLifecycle()
    val replySucceeded by viewModel.replySucceeded.collectAsStateWithLifecycle()
    val favoriteError by viewModel.favoriteError.collectAsStateWithLifecycle()
    val favoriteFolderUiState by viewModel.favoriteFolderUiState.collectAsStateWithLifecycle()
    val favoriteBusy by viewModel.favoriteBusy.collectAsStateWithLifecycle()
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val imeVisible by remember(ime, density) {
        derivedStateOf(structuralEqualityPolicy()) { ime.getBottom(density) > 0 }
    }
    val dockBlocked = replyOpen || pagePickerOpen || jumpOpen || menuOpen ||
        openFloorMenuPid != null || favoriteError != null ||
        favoriteFolderUiState !is FavoriteFolderUiState.Closed || dockPressed ||
        viewerUrl.value != null || imeVisible || dockHasFocus || touchExploration
    val readingState = if (webFallback.value) null else s as? PostUiState.Success
    val openingPost = readingState?.posts?.firstOrNull()?.takeIf { it.lou == 0 }
    val topicTitle = openingPost?.subject.orEmpty().ifBlank { subject }
    var openingTitleHeight by remember(viewModel.tid, openingPost?.renderKey()) { mutableIntStateOf(0) }
    val openingInset = with(density) { openingTopPadding(mediumReading).roundToPx() }
    val openingRow = if (readingState?.fromCache == true) 1 else 0
    val titleInToolbar by remember(viewModel.tid, openingPost?.renderKey(), openingRow, openingInset, topicTitle) {
        derivedStateOf(structuralEqualityPolicy()) {
            val first = listState.firstVisibleItemIndex
            openingPost == null || first > openingRow ||
                (first == openingRow && topicTitle.isNotBlank() && openingTitleHeight > 0 &&
                    listState.firstVisibleItemScrollOffset >= openingInset + openingTitleHeight)
        }
    }
    // A long opening floor shares the outer list so offscreen blocks stay unmeasured.
    val openingBodyChunks = openingPost?.let {
        readingState?.renderData?.get(it.renderKey())?.openingChunks
    }.orEmpty()
    val extraOpeningRows = (openingBodyChunks.size - 1).coerceAtLeast(0)
    val readingPage by remember(readingState, listState, onlyAuthor, extraOpeningRows) {
        derivedStateOf(structuralEqualityPolicy()) {
            readingState?.let {
                if (onlyAuthor) it.page else readingPageForVisibleIndex(
                    it.posts, listState.firstVisibleItemIndex, it.fromCache, it.page, it.totalPages,
                    it.pageSize, extraOpeningRows
                )
            } ?: 1
        }
    }

    LaunchedEffect(readingDockMode) { dockState.updateMode(readingDockMode) }
    LaunchedEffect(dockState.stage, dockState.timerEpoch, dockBlocked) {
        if (dockBlocked) return@LaunchedEffect
        when (dockState.stage) {
            ReaderDockStage.EXPANDED -> dockState.idleAfter(2800)
            ReaderDockStage.PEEK -> dockState.idleAfter(4500)
            ReaderDockStage.HIDDEN -> Unit
        }
    }

    if (favoriteError != null && favoriteFolderUiState is FavoriteFolderUiState.Closed) {
        AlertDialog(
            onDismissRequest = viewModel::dismissFavoriteError,
            title = { Text("收藏失败") },
            text = { Text(favoriteError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissFavoriteError) { Text("知道了") }
            }
        )
    }

    if (favoriteFolderUiState !is FavoriteFolderUiState.Closed) {
        val folderState = favoriteFolderUiState
        AlertDialog(
            onDismissRequest = {
                if (!favoriteBusy) {
                    viewModel.dismissFavoriteFolders()
                    viewModel.dismissFavoriteError()
                }
            },
            title = { Text("选择收藏文件夹") },
            text = {
                when (folderState) {
                    FavoriteFolderUiState.Closed -> Unit
                    FavoriteFolderUiState.Loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("正在读取 NGA 文件夹…")
                    }
                    is FavoriteFolderUiState.Error -> Text(folderState.message)
                    is FavoriteFolderUiState.Ready -> {
                        val selection = folderState.selection
                        Column(
                            Modifier.heightIn(
                                max = (LocalConfiguration.current.screenHeightDp * 0.42f).dp
                            ).verticalScroll(rememberScrollState())
                                .testTag("post-favorite-folder-list"),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (selection.hasLocalCopy && selection.selectedIds.isEmpty()) {
                                Text(
                                    "此帖已有本地收藏，尚未确认在 NGA 文件夹中。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                            if (selection.folders.isEmpty()) {
                                Text("当前账号还没有云收藏文件夹，可新建一个并收藏此帖。")
                            }
                            selection.folders.forEach { folder ->
                                val selected = folder.id in selection.selectedIds
                                val subtitle = "${folder.count} 个主题" +
                                    (if (folder.isDefault) " · 默认" else "") +
                                    (if (selected) " · 已收藏" else " · 点按收藏到此文件夹")
                                val rowModifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (selected) Modifier else Modifier.clickable(enabled = !favoriteBusy) {
                                            viewModel.addToFavoriteFolder(folder.id)
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                Row(
                                    modifier = rowModifier,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (selected) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(folder.name, style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.testTag("post-favorite-folder-label-${folder.id}"))
                                        Text(
                                            subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        TextButton(
                                            onClick = { pendingFavoriteRemoval = Triple(folder.id, folder.name, folder.count == 1) },
                                            enabled = !favoriteBusy,
                                            modifier = Modifier.testTag("post-favorite-remove-${folder.id}")
                                        ) { Text("移除") }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !favoriteBusy) { pendingFavoriteCreation = true }
                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                                    .testTag("post-favorite-create-folder"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Text("新建云收藏夹并收藏此帖",
                                    modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (folderState is FavoriteFolderUiState.Error) {
                    TextButton(onClick = viewModel::openFavoriteFolders) { Text("重新读取") }
                } else {
                    TextButton(onClick = viewModel::dismissFavoriteFolders,
                        enabled = !favoriteBusy) { Text("完成") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.dismissFavoriteFolders()
                    viewModel.dismissFavoriteError()
                }, enabled = !favoriteBusy) { Text("关闭") }
            }
        )
    }
    pendingFavoriteRemoval?.let { (folderId, folderName, lastInFolder) ->
        AlertDialog(
            onDismissRequest = { pendingFavoriteRemoval = null },
            title = { Text(if (lastInFolder) "删除收藏夹并取消收藏" else "从文件夹移除") },
            text = { Text(if (lastInFolder)
                "“$folderName”只有此主题。确认后将删除这个 NGA 收藏夹及其中的收藏，收藏夹本身也会消失。"
                else "确定从“$folderName”移除此主题吗？") },
            confirmButton = {
                TextButton(onClick = {
                    pendingFavoriteRemoval = null
                    if (lastInFolder) viewModel.removeLastFavoriteAndFolder(folderId, folderName)
                    else viewModel.removeFromFavoriteFolder(folderId)
                }, modifier = Modifier.testTag(if (lastInFolder)
                    "post-favorite-confirm-delete-folder" else "post-favorite-confirm-remove")) {
                    Text(if (lastInFolder) "删除收藏夹" else "移除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFavoriteRemoval = null }) { Text("保留") }
            }
        )
    }
    if (pendingFavoriteCreation) {
        AlertDialog(
            onDismissRequest = { pendingFavoriteCreation = false },
            title = { Text("新建云收藏夹") },
            text = { Text("将在 NGA 新建收藏夹，并把此帖收藏进去。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingFavoriteCreation = false
                    viewModel.createFavoriteFolderAndAdd()
                }, modifier = Modifier.testTag("post-favorite-confirm-create-folder")) {
                    Text("新建并收藏")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFavoriteCreation = false }) { Text("取消") }
            }
        )
    }

    // 回复结果提示
    LaunchedEffect(replyResult, replySucceeded) {
        replyResult?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            if (replySucceeded) {
                replyOpen = false
            }
            viewModel.consumeReplyResult()
        }
    }

    val latestReplyOpen by rememberUpdatedState(replyOpen)
    DisposableEffect(Unit) {
        onDispose { if (latestReplyOpen) viewModel.flushReplyDraft() }
    }

    // 滚到底部附近自动加载下一页（无限滚动）
    val canPrefetch = readingState != null && readingState.page < readingState.totalPages &&
        loadError == null && targetFloor == null && !isRefreshing
    LaunchedEffect(listState, canPrefetch) {
        if (!canPrefetch) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            total > 0 && info.visibleItemsInfo.size < total &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= total - 4
        }.collect { nearEnd ->
            if (nearEnd) viewModel.loadMore()
        }
    }

    LaunchedEffect(s, targetFloor, webFallback.value) {
        if (webFallback.value) return@LaunchedEffect
        val current = s as? PostUiState.Success ?: return@LaunchedEffect
        val target = targetFloor ?: return@LaunchedEffect
        val index = current.posts.indexOfFirst { it.lou >= target }.takeIf { it >= 0 } ?: 0
        listState.scrollToItem(postLazyItemIndex(index, current.fromCache, extraOpeningRows))
        // Save the floor only after the target is actually on screen; the old
        // firstVisibleItemIndex can still point at the preceding page meanwhile.
        viewModel.consumeTargetFloor()
        current.posts.getOrNull(visiblePostIndex(listState.firstVisibleItemIndex, current.fromCache, extraOpeningRows))
            ?.let { viewModel.updateReadFloor(it.lou) }
    }

    LaunchedEffect(s, listState, targetFloor, webFallback.value) {
        if (webFallback.value || targetFloor != null) return@LaunchedEffect
        val current = s as? PostUiState.Success ?: return@LaunchedEffect
        snapshotFlow {
            if (listState.isScrollInProgress) null
            else visiblePostIndex(listState.firstVisibleItemIndex, current.fromCache, extraOpeningRows)
        }.collect { index ->
            // A newly requested target wins over the old idle list anchor.
            if (index != null && viewModel.targetFloor.value == null) {
                current.posts.getOrNull(index)
                    ?.let { viewModel.updateReadFloor(it.lou) }
            }
        }
    }

    SwipeBackContainer(
        onBack = { nav.popBackStack() },
        enabled = viewerUrl.value == null && !replyOpen && !pagePickerOpen && !jumpOpen &&
            favoriteFolderUiState is FavoriteFolderUiState.Closed,
        // WebView 必须独占内容区触摸；否则斜向的上下滑会被全屏右滑返回识别器截断。
        // 网页模式仍保留 Android 左侧边缘的系统预测性返回。
        contentSwipeEnabled = !webFallback.value
    ) {
        Box(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
        ) {
        Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .heightIn(min = if (mediumReading) 62.dp else if (layoutPolicy.compactHeight) 48.dp else 56.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = if (mediumReading) 23.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onShowBoards != null && layoutPolicy.readerTwoPane) {
                IconButton(onClick = { nav.popBackStack() }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (boardName != null) "返回主题列表" else "返回",
                        modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onShowBoards, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Menu, contentDescription = "打开版块导航",
                        modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(
                    Modifier.clickable(role = Role.Button) { nav.popBackStack() }
                        .heightIn(min = 48.dp).widthIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null,
                        modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(if (boardName != null) "主题列表" else "返回",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
            val toolbarTitle = if (titleInToolbar) topicTitle.ifBlank { boardName.orEmpty() }
                else if (onShowBoards != null && layoutPolicy.readerTwoPane) boardName.orEmpty() else ""
            val toolbarTitleAlpha = remember(toolbarTitle) { Animatable(0.78f) }
            LaunchedEffect(toolbarTitleAlpha) {
                toolbarTitleAlpha.animateTo(1f, tween(NgaMotion.StateMillis))
            }
            Text(
                toolbarTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
                    .testTag("reader-toolbar-title")
                    .graphicsLayer { alpha = toolbarTitleAlpha.value }
            )
            if (onToggleFocus != null && layoutPolicy.readerTwoPane) {
                Surface(onClick = onToggleFocus, shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.heightIn(min = 48.dp)) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (isFocusMode) "恢复双栏" else "专注阅读",
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            IconButton(onClick = viewModel::openFavoriteFolders, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (fav) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = if (fav) "管理收藏文件夹" else "选择收藏文件夹",
                    modifier = Modifier.size(20.dp),
                    tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = "更多",
                        modifier = Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (viewModel.cacheOnly) "返回在线主题" else "查看缓存主题") },
                            onClick = {
                                menuOpen = false
                                webFallback.value = false
                                viewModel.toggleCache(readingPage)
                            }
                        )
                        DropdownMenuItem(
                            enabled = !viewModel.cacheOnly,
                            text = { Text("回复帖子") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, null) },
                            onClick = {
                                menuOpen = false
                                viewModel.prepareReplyDraft()
                                replyOpen = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("翻页") },
                            leadingIcon = { Icon(Icons.Filled.SwapVert, null) },
                            onClick = {
                                menuOpen = false
                                pageText = readingPage.toString()
                                pagePickerOpen = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (dockState.stage == ReaderDockStage.HIDDEN) "显示阅读操作" else "收起阅读操作") },
                            leadingIcon = { Icon(Icons.Filled.ExpandLess, null) },
                            onClick = {
                                menuOpen = false
                                if (dockState.stage == ReaderDockStage.HIDDEN) dockState.expand() else dockState.hide()
                            }
                        )
                        DropdownMenuItem(
                            enabled = !viewModel.cacheOnly,
                            text = { Text(if (onlyAuthor) "查看全部回复" else "只看楼主") },
                            leadingIcon = { Icon(Icons.Filled.PersonSearch, null) },
                            onClick = {
                                menuOpen = false
                                viewModel.toggleOnlyAuthor()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (watching) "取消关注主题" else "关注主题") },
                            leadingIcon = {
                                Icon(
                                    if (watching) Icons.Filled.NotificationsOff else Icons.Filled.NotificationsActive,
                                    null
                                )
                            },
                            onClick = {
                                menuOpen = false
                                viewModel.toggleWatching()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("跳转楼层") },
                            leadingIcon = { Icon(Icons.Filled.SwapVert, null) },
                            onClick = {
                                menuOpen = false
                                jumpText = ""
                                jumpOpen = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("刷新当前页") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            onClick = {
                                menuOpen = false
                                viewModel.refresh()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("分享链接") },
                            leadingIcon = { Icon(Icons.Filled.Share, null) },
                            onClick = {
                                menuOpen = false
                                val url = NgaDomains.url(ngaDomain, "read.php?tid=${viewModel.tid}")
                                ctx.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, subject)
                                            putExtra(Intent.EXTRA_TEXT, url)
                                        },
                                        "分享帖子"
                                    )
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("在浏览器打开") },
                            leadingIcon = { Icon(Icons.Filled.OpenInBrowser, null) },
                            onClick = {
                                menuOpen = false
                                ctx.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(NgaDomains.url(ngaDomain, "read.php?tid=${viewModel.tid}"))
                                    )
                                )
                            }
                        )
                    }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
        ReaderFloorProgressBar(readingState, listState, totalRows, extraOpeningRows)
        if (notificationTargetMissing && readingState != null) {
            TextButton(onClick = { webFallback.value = true }) {
                Text("本页未找到提醒楼层 · 在网页版定位")
            }
        }
        if (webFallback.value) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                var attempt by remember { mutableIntStateOf(0) }
                var ready by remember(viewModel, ngaDomain, attempt) { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(viewModel, ngaDomain, attempt) {
                    viewModel.prepareWebCookies()
                    ready = viewModel.webCookiesReady.value
                }
                when (ready) {
                    true -> WebPageView(NgaDomains.url(ngaDomain, viewModel.webReadPath()))
                    false -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text("暂时无法同步网页登录状态")
                        TextButton(onClick = { attempt++ }) { Text("重试同步") }
                        TextButton(onClick = { webFallback.value = false }) { Text("返回原生阅读") }
                    }
                    null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        } else {
        refreshError?.let { message ->
            TextButton(
                onClick = viewModel::retryRefresh,
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer)
                    .testTag("reader-refresh-error")
            ) {
                Text(message, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer)
                Text("重新加载", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            val loadedAlpha = rememberLoadedContentAlpha(s is PostUiState.Success)
            when (val cur = s) {
                is PostUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                is PostUiState.Error -> if (viewModel.cacheOnly) {
                    TextButton(onClick = { viewModel.toggleCache(readingPage) }) { Text(cur.msg + " · 返回在线主题") }
                } else PostErrorView(cur.msg, viewModel::retryPage) { webFallback.value = true }
                is PostUiState.Success -> {
                    val posts = cur.posts
                    val firstReplyPid = posts.firstOrNull { it.lou > 0 }?.pid
                    LazyColumn(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
                            .loadedSurfaceFade(loadedAlpha, MaterialTheme.colorScheme.surface)
                            .nestedScroll(dockState.nestedScrollConnection)
                            .testTag("post-reading-list"),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 128.dp)
                    ) {
                        if (cur.fromCache) {
                            item(key = "offline-banner", contentType = "offline-banner") {
                                Text(
                                    if (viewModel.cacheOnly) "正在查看缓存主题" else cur.cacheReason?.let { "正在显示缓存 · ${it.take(80)}" } ?: "当前显示离线缓存 · 下拉刷新可重试",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                        }
                        items(
                            posts.size + extraOpeningRows,
                            key = { row ->
                                val post = posts[visiblePostIndex(row, false, extraOpeningRows)]
                                if (row in 1..extraOpeningRows) "opening:${post.renderKey()}:$row"
                                else post.pid.ifBlank { post.lou }
                            },
                            contentType = { row -> if (row in 1..extraOpeningRows) "opening-body" else "post-floor" }
                        ) { row ->
                            val post = posts[visiblePostIndex(row, false, extraOpeningRows)]
                            val openingBlocks = openingBodyChunks.getOrNull(row)
                            val showStart = openingBlocks == null || row == 0
                            val showEnd = openingBlocks == null || row == extraOpeningRows
                            Box(Modifier.fillMaxWidth()) {
                            Box(Modifier.align(Alignment.Center).widthIn(max = 720.dp).fillMaxWidth()) {
                            PostCard(
                                post = post,
                                renderData = cur.renderData[post.renderKey()],
                                mediumReading = mediumReading,
                                readingTextScale = readingTextScale,
                                topicTitle = topicTitle,
                                onTitleHeightChanged = { openingTitleHeight = it },
                                isFirstReply = post.pid == firstReplyPid,
                                replyCount = (totalRows - 1).coerceAtLeast(0),
                                partBody = openingBlocks,
                                showStart = showStart,
                                showEnd = showEnd,
                                onImage = { viewerUrl.value = it },
                                onJumpToFloor = { floor ->
                                    val idx = posts.indexOfFirst { it.lou == floor }
                                    if (idx >= 0) {
                                        scope.launch {
                                            listState.scrollToItemWithMotion(postLazyItemIndex(idx, cur.fromCache, extraOpeningRows))
                                        }
                                    } else {
                                        Toast.makeText(ctx, "该楼层尚未加载", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onReply = reply@{ target, quote ->
                                    if (viewModel.cacheOnly) {
                                        Toast.makeText(ctx, "请先返回在线主题", Toast.LENGTH_SHORT).show()
                                        return@reply
                                    }
                                    if (target.pid.isBlank()) {
                                        Toast.makeText(ctx, "无法识别回复楼层", Toast.LENGTH_SHORT).show()
                                        return@reply
                                    }
                                    viewModel.setReplyTarget(target, quote)
                                    replyOpen = true
                                },
                                onOpenUser = { target ->
                                    if (target.authorId.isNotBlank() && target.authorId.toLongOrNull()?.let { it > 0 } == true) {
                                        nav.navigate(Routes.userRoute(target.authorId, target.author))
                                    } else {
                                        Toast.makeText(ctx, "匿名用户没有公开主页", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onFloorMenuChanged = { open ->
                                    if (open) openFloorMenuPid = post.pid
                                    else if (openFloorMenuPid == post.pid) openFloorMenuPid = null
                                }
                            )
                            }
                            if (readingDockMode == ReadingDockMode.BOOKS) {
                                Box(Modifier.matchParentSize()) {
                                    Box(Modifier.align(Alignment.CenterStart).width(20.dp).fillMaxHeight()
                                        .clickable { dockState.onBlankMarginTap() }
                                        .semantics { contentDescription = "轻触空白，显示阅读操作" })
                                    Box(Modifier.align(Alignment.CenterEnd).width(20.dp).fillMaxHeight()
                                        .clickable { dockState.onBlankMarginTap() }
                                        .semantics { contentDescription = "轻触空白，显示阅读操作" })
                                }
                            }
                            }
                            if (showEnd) HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                        if (isLoadingMore) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else if (loadError != null) {
                            item {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(loadError ?: "加载失败", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = { viewModel.retryMore() }) { Text("重试") }
                                }
                            }
                        } else if (cur.page >= cur.totalPages) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) {
                                    Text("— 没有更多了 —", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        } else {
                            item {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { viewModel.loadMore() }) {
                                        Text("加载下一页（${cur.page}/${cur.totalPages}）")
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
        if (!viewModel.cacheOnly && readingState != null && readingState.posts.isNotEmpty()) {
            val dockVisible = dockState.stage != ReaderDockStage.HIDDEN && !replyOpen &&
                !pagePickerOpen && !jumpOpen && viewerUrl.value == null && !imeVisible
            AnimatedVisibility(
                visible = dockVisible,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                enter = NgaMotion.overlayEnter,
                exit = NgaMotion.overlayExit
            ) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val localReaderWidthDp = maxWidth.value
            ReaderDock(
                stage = dockState.lastVisibleStage,
                interactive = dockVisible,
                replyCount = (totalRows - 1).coerceAtLeast(0),
                isFavorite = fav,
                onlyAuthor = onlyAuthor,
                onExpand = dockState::expand,
                onFavorite = viewModel::toggleFavorite,
                onReply = {
                    viewModel.prepareReplyDraft()
                    replyOpen = true
                },
                onJump = {
                    jumpText = ""
                    jumpOpen = true
                },
                onOnlyAuthor = {
                    viewModel.toggleOnlyAuthor()
                },
                onFocusChanged = { dockHasFocus = it },
                onInteraction = dockState::resetIdleTimer,
                onPressChanged = { dockPressed = it },
                availableWidthDp = localReaderWidthDp
            )
            }
            }
        }
        }
    }

    if (pagePickerOpen) {
        val current = s as? PostUiState.Success
        val maxPage = current?.totalPages?.coerceAtLeast(1) ?: 1
        val selectedPage = pageText.toIntOrNull()
        ModalBottomSheet(
            onDismissRequest = { pagePickerOpen = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("翻页", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "共 $maxPage 页",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = pageText,
                    onValueChange = { value -> pageText = value.filter(Char::isDigit).take(6) },
                    label = { Text("页码") },
                    supportingText = { Text("输入 1–$maxPage") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            val target = ((selectedPage ?: current?.page ?: 1) - 1).coerceAtLeast(1)
                            pagePickerOpen = false
                            viewModel.goToPage(target)
                        },
                        enabled = (selectedPage ?: current?.page ?: 1) > 1,
                        modifier = Modifier.weight(1f)
                    ) { Text("上一页") }
                    TextButton(
                        onClick = {
                            val target = ((selectedPage ?: current?.page ?: 1) + 1).coerceAtMost(maxPage)
                            pagePickerOpen = false
                            viewModel.goToPage(target)
                        },
                        enabled = (selectedPage ?: current?.page ?: 1) < maxPage,
                        modifier = Modifier.weight(1f)
                    ) { Text("下一页") }
                }
                Button(
                    onClick = {
                        pagePickerOpen = false
                        viewModel.goToPage(selectedPage ?: 1)
                    },
                    enabled = selectedPage != null && selectedPage in 1..maxPage,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("前往第 ${selectedPage ?: "-"} 页") }
            }
        }
    }

    if (jumpOpen) {
        val floor = jumpText.toIntOrNull()
        AlertDialog(
            onDismissRequest = { jumpOpen = false },
            title = { Text("跳转楼层") },
            text = {
                Column {
                    Text("可输入 0–$totalRows，0 表示主楼。")
                    OutlinedTextField(
                        value = jumpText,
                        onValueChange = { value -> jumpText = value.filter(Char::isDigit).take(8) },
                        label = { Text("楼层") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = floor != null && floor in 0..totalRows,
                    onClick = {
                        jumpOpen = false
                        viewModel.jumpToFloor(floor ?: 0)
                    }
                ) { Text("跳转") }
            },
            dismissButton = { TextButton(onClick = { jumpOpen = false }) { Text("取消") } }
        )
    }

    // 全屏图片查看器（覆盖在内容之上）
    viewerUrl.value?.let { url ->
        Dialog(
            onDismissRequest = { viewerUrl.value = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            ZoomableImageOverlay(url = url, onClose = { viewerUrl.value = null })
        }
    }

    // 可展开的回复编辑器：为键盘、长文本和后续引用/图片工具栏预留空间。
    if (replyOpen) {
        NativeReplySheet(nav, viewModel, replyNavState, s, ngaDomain, imeVisible) { replyOpen = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeReplySheet(
    nav: NavHostController,
    viewModel: PostViewModel,
    replyNavState: androidx.lifecycle.SavedStateHandle?,
    s: PostUiState,
    ngaDomain: String,
    imeVisible: Boolean,
    close: () -> Unit
) {
    val layoutPolicy = LocalV8LayoutPolicy.current
    val replyTarget by viewModel.replyTarget.collectAsStateWithLifecycle()
    val savedDraft by viewModel.draftContent.collectAsStateWithLifecycle()
    val draftFeedback by viewModel.draftFeedback.collectAsStateWithLifecycle()
    val replying by viewModel.replying.collectAsStateWithLifecycle()
    val sending by rememberUpdatedState(replying)
    var confirmClearReplyDraft by remember(replyTarget) { mutableStateOf(false) }
    val editorReady = draftFeedback != DraftFeedback.Loading && draftFeedback != DraftFeedback.RestoreFailed
    val configuration = LocalConfiguration.current
    val compactReplySheet = layoutPolicy.compactHeight || configuration.screenHeightDp < 520 ||
        (configuration.screenWidthDp < 600 && configuration.screenHeightDp < 720)
    val replyUnavailable = replyUnavailableReason(s, viewModel.cacheOnly)
    val replyForumId = (s as? PostUiState.Success)?.posts?.firstOrNull()?.fid.orEmpty()
    ModalBottomSheet(
        onDismissRequest = {
            if (!replying) {
                viewModel.flushReplyDraft()
                close()
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = compactReplySheet,
            confirmValueChange = { it != SheetValue.Hidden || !sending }
        ),
        dragHandle = if (compactReplySheet) null else ({ BottomSheetDefaults.DragHandle() })
    ) {
        val replyImeVisible = imeVisible || WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val compactTyping = compactReplySheet && replyImeVisible
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = if (compactReplySheet) 12.dp else 20.dp)
                .padding(bottom = if (compactTyping) 4.dp else 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    replyTarget?.let {
                        if (it.quote) "引用 #${it.floor} · ${formatAuthorName(it.author)}"
                        else "回复 #${it.floor} · ${formatAuthorName(it.author)}"
                    } ?: "回复帖子",
                    style = if (compactReplySheet) MaterialTheme.typography.titleMedium
                        else MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = {
                    viewModel.flushReplyDraft()
                    close()
                }, enabled = !replying) {
                    Text("取消")
                }
                TextButton(
                    onClick = { viewModel.reply(savedDraft) },
                    enabled = editorReady && !replying && savedDraft.isNotBlank() && replyUnavailable == null
                ) {
                    if (replying) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("发送")
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = savedDraft,
                    onValueChange = { viewModel.saveDraft(it) },
                    enabled = editorReady && !replying,
                    placeholder = { Text("写下你的回复……") },
                    minLines = if (compactReplySheet || replyImeVisible) 2 else 5,
                    maxLines = if (compactTyping) 4 else 10,
                    modifier = Modifier.fillMaxWidth().testTag("native-reply-field")
                )
                if (!compactTyping) {
                    if (editorReady && !replying && savedDraft.isNotBlank()) {
                        TextButton(onClick = { confirmClearReplyDraft = true }) { Text("清空此草稿") }
                    }
                    TextButton(
                        onClick = {
                            viewModel.flushReplyDraft()
                            replyNavState?.apply {
                                remove<android.os.Bundle>(ADVANCED_REPLY_DRAFT)
                                if (savedDraft.isNotBlank()) {
                                    this[ADVANCED_REPLY_DRAFT] = advancedReplyHandoff(
                                        replyForumId, viewModel.tid, replyTarget?.pid, replyTarget?.quote == true, savedDraft
                                    )
                                }
                            }
                            close()
                            nav.navigate(
                                Routes.webReplyRoute(
                                    ngaDomain,
                                    replyForumId,
                                    viewModel.tid,
                                    replyTarget?.pid,
                                    quote = replyTarget?.quote == true
                                )
                            )
                        },
                        modifier = Modifier.align(Alignment.End),
                        enabled = editorReady && !replying && replyForumId.isNotBlank()
                    ) {
                        Text("图片、附件与高级格式")
                    }
                }
                if (!compactTyping || draftFeedback == DraftFeedback.SaveFailed ||
                    draftFeedback == DraftFeedback.RestoreFailed) Text(
                    draftFeedback.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (draftFeedback == DraftFeedback.SaveFailed ||
                        draftFeedback == DraftFeedback.RestoreFailed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
                if (replyUnavailable != null && editorReady && savedDraft.isNotBlank()) {
                    Text(replyUnavailable, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (draftFeedback == DraftFeedback.SaveFailed) {
                    TextButton(onClick = viewModel::flushReplyDraft) {
                        Text("重试保存")
                    }
                } else if (draftFeedback == DraftFeedback.RestoreFailed) {
                    TextButton(onClick = viewModel::retryReplyDraft) { Text("重试读取") }
                }
            }
        }
    }
    if (confirmClearReplyDraft) {
        AlertDialog(
            onDismissRequest = { confirmClearReplyDraft = false },
            title = { Text("清空此草稿？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearReplyDraft = false
                    viewModel.discardDraft()
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearReplyDraft = false }) { Text("保留草稿") }
            }
        )
    }
}

internal fun readingPageForVisibleIndex(
    posts: List<Post>,
    firstVisibleItemIndex: Int,
    fromCache: Boolean,
    fallbackPage: Int,
    totalPages: Int,
    pageSize: Int = LEGACY_POST_PAGE_SIZE,
    extraOpeningRows: Int = 0
): Int {
    if (posts.isEmpty()) return fallbackPage
    val postIndex = visiblePostIndex(firstVisibleItemIndex, fromCache, extraOpeningRows)
        .coerceAtMost(posts.lastIndex)
    return pageForFloor(posts[postIndex].lou, pageSize).coerceIn(1, totalPages.coerceAtLeast(1))
}

/** The offline banner and opening continuations occupy rows without adding floors. */
internal fun postLazyItemIndex(postIndex: Int, fromCache: Boolean, extraOpeningRows: Int = 0): Int =
    postIndex + (if (fromCache) 1 else 0) + (if (postIndex > 0) extraOpeningRows else 0)

internal fun visiblePostIndex(
    firstVisibleItemIndex: Int,
    fromCache: Boolean,
    extraOpeningRows: Int = 0
): Int =
    (firstVisibleItemIndex - (if (fromCache) 1 else 0) - extraOpeningRows).coerceAtLeast(0)

/** Per-pixel scroll invalidates this strip's drawing without measuring the reader. */
@Composable
private fun ReaderFloorProgressBar(
    readingState: PostUiState.Success?,
    listState: LazyListState,
    totalRows: Int,
    extraOpeningRows: Int
) {
    val progress by remember(readingState, listState, totalRows, extraOpeningRows) {
        derivedStateOf(structuralEqualityPolicy()) {
            readingState?.let { state ->
                val firstVisible = listState.firstVisibleItemIndex
                readingFloorProgress(
                    state.posts,
                    firstVisible,
                    listState.firstVisibleItemScrollOffset,
                    listState.layoutInfo.visibleItemsInfo.firstOrNull {
                        it.index == firstVisible
                    }?.size ?: 0,
                    state.fromCache,
                    totalRows,
                    extraOpeningRows
                )
            }
        }
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val active = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().height(2.dp).drawBehind {
        drawRect(track)
        val fraction = progress ?: 0f
        if (fraction > 0f) {
            val width = size.width * fraction
            val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
            drawRect(active, topLeft = Offset(start, 0f), size = Size(width, size.height))
        }
    })
}

/** Floor-based progress stays stable when more pages load or an offline banner is inserted. */
internal fun readingFloorProgress(
    posts: List<Post>,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    firstVisibleItemSize: Int,
    fromCache: Boolean,
    totalRows: Int,
    extraOpeningRows: Int = 0
): Float? {
    if (totalRows <= 0 || posts.isEmpty()) return null
    val postIndex = visiblePostIndex(firstVisibleItemIndex, fromCache, extraOpeningRows)
        .coerceAtMost(posts.lastIndex)
    val postItemIndex = postLazyItemIndex(postIndex, fromCache, extraOpeningRows)
    val rowOffset = firstVisibleItemIndex - postItemIndex
    val extraRows = if (postIndex == 0) extraOpeningRows else 0
    val rowFraction = if (firstVisibleItemSize > 0) {
        (firstVisibleItemScrollOffset.toFloat() / firstVisibleItemSize).coerceIn(0f, 1f)
    } else 0f
    val fraction = when {
        rowOffset < 0 -> 0f // offline banner
        rowOffset > extraRows -> 1f // footer after the last loaded floor
        // Later opening rows have no measured height yet; interpolate within the current row.
        else -> (rowOffset + rowFraction) / (extraRows + 1)
    }
    return ((posts[postIndex].lou.coerceAtLeast(0) + fraction) / totalRows)
        .coerceIn(0f, 1f)
}

/** Keep the visual page label compact; semantics and the page sheet retain the full count. */
internal fun compactPageLabel(currentPage: Int, totalPages: Int, largeText: Boolean): String {
    val full = "$currentPage/$totalPages"
    val page = currentPage.toString()
    return when {
        full.length <= (if (largeText) 3 else 5) -> full
        page.length <= (if (largeText) 5 else 8) -> page
        else -> "页"
    }
}

private fun openingTopPadding(mediumReading: Boolean) = if (mediumReading) 28.dp else 20.dp

/** 连续讨论流中的单个楼层：标题、作者、正文和楼中楼保持清晰但克制的层级。 */
@Composable
private fun PostCard(
    post: Post,
    renderData: PostRenderData?,
    mediumReading: Boolean,
    readingTextScale: Float,
    topicTitle: String,
    onTitleHeightChanged: (Int) -> Unit,
    isFirstReply: Boolean,
    replyCount: Int,
    partBody: List<PostBlock>?,
    showStart: Boolean,
    showEnd: Boolean,
    onImage: (String) -> Unit,
    onJumpToFloor: (Int) -> Unit,
    onReply: (Post, Boolean) -> Unit,
    onOpenUser: (Post) -> Unit,
    onFloorMenuChanged: (Boolean) -> Unit
) {
    val blocks = partBody ?: renderData?.body.orEmpty()
    val sigBlocks = renderData?.signature.orEmpty()
    val showSignatures = LocalShowSignatures.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val mainBody = post.lou == 0
    val baseBody = MaterialTheme.typography.bodyLarge
    val replyBody = MaterialTheme.typography.bodyMedium
    val bodyStyle = remember(baseBody, replyBody, mainBody, mediumReading) {
        if (mainBody) baseBody.copy(
            fontSize = baseBody.fontSize * if (mediumReading) 1.125f else 1f,
            lineHeight = baseBody.lineHeight * if (mediumReading) 33f / 26f else 30f / 26f
        ) else replyBody.copy(
            fontSize = replyBody.fontSize * if (mediumReading) 16f / 14f else 15f / 14f,
            lineHeight = replyBody.lineHeight * if (mediumReading) 27.5f / 22f else 26f / 22f
        )
    }
    var floorMenuOpen by remember(post.pid) { mutableStateOf(false) }
    if (floorMenuOpen) {
        DisposableEffect(post.pid) {
            onFloorMenuChanged(true)
            onDispose { onFloorMenuChanged(false) }
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .padding(
                // Keep text and links outside the 20 dp edge gestures in Books mode.
                start = if (mediumReading) 40.dp else 20.dp,
                end = if (mediumReading) 40.dp else 20.dp,
                top = if (!showStart) 0.dp else if (mainBody) openingTopPadding(mediumReading) else 14.dp,
                bottom = if (!showEnd) 0.dp else if (mainBody) 20.dp else 10.dp
            )
    ) {
        if (showStart) {
        if (mainBody && topicTitle.isNotBlank()) {
            Text(
                topicTitle,
                modifier = Modifier.semantics { heading() }.onSizeChanged { onTitleHeightChanged(it.height) },
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = (if (mediumReading) 32.sp else 26.sp) * readingTextScale,
                    lineHeight = (if (mediumReading) 45.sp else 36.sp) * readingTextScale,
                    letterSpacing = (-0.4).sp,
                    lineBreak = LineBreak.Heading
                ),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(if (mediumReading) 18.dp else 12.dp))
        } else if (isFirstReply) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("全部回复", modifier = Modifier.semantics { heading() },
                    fontSize = if (mediumReading) 21.sp else 18.sp,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("${replyCount.coerceAtLeast(0)} 条讨论",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
        }
        // Large accessibility text needs the full width for a date and time.
        val dateBelowAuthor = LocalDensity.current.fontScale >= 1.3f && !mediumReading
        val dateStyle = MaterialTheme.typography.labelSmall.copy(
            fontSize = 12.sp, lineHeight = 17.sp
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val author = remember(post.author) { formatAuthorName(post.author) }
            AuthorAvatar(post.avatar, author, if (mainBody && mediumReading) 40.dp else if (mainBody) 35.dp else 30.dp)
            Column(Modifier.weight(1f).padding(start = if (mediumReading) 13.dp else 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        author,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = if (mainBody) 14.sp else 13.sp, lineHeight = 19.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (post.lou == 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 7.dp)
                        ) {
                            Text(
                                "楼主",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!dateBelowAuthor) {
                    Spacer(Modifier.height(3.dp))
                    Text(formatRelative(post.postDate), style = dateStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "#${post.lou}",
                modifier = Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(onClick = { floorMenuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = "${post.lou}楼操作",
                        modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (floorMenuOpen) DropdownMenu(
                    expanded = floorMenuOpen,
                    onDismissRequest = { floorMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("回复这层") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, null) },
                        onClick = {
                            floorMenuOpen = false
                            onReply(post, false)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("引用这层") },
                        leadingIcon = { Icon(Icons.Filled.FormatQuote, null) },
                        onClick = {
                            floorMenuOpen = false
                            onReply(post, true)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("复制内容") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                        onClick = {
                            floorMenuOpen = false
                            clipboard.setText(AnnotatedString(post.content))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("查看用户主页") },
                        leadingIcon = { Icon(Icons.Filled.PersonSearch, null) },
                        onClick = {
                            floorMenuOpen = false
                            onOpenUser(post)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("分享本楼链接") },
                        leadingIcon = { Icon(Icons.Filled.Link, null) },
                        onClick = {
                            floorMenuOpen = false
                            val url = "https://bbs.nga.cn/read.php?tid=${post.tid}&pid=${post.pid}"
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, url)
                                    },
                                    "分享本楼"
                                )
                            )
                        }
                    )
                }
            }
        }
        if (dateBelowAuthor && post.postDate > 0) {
            Text(formatRelative(post.postDate), style = dateStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("post-date-${post.lou}"))
        }
        if (mainBody) {
            Spacer(Modifier.height(if (mediumReading) 18.dp else 12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(if (mediumReading) 22.dp else 16.dp))
        } else {
            Spacer(Modifier.height(6.dp))
        }
        }
        // 正文
        Column(Modifier.fillMaxWidth().testTag("post-body")) {
            blocks.forEach { block -> RenderBlock(block, onImage, onJumpToFloor, bodyStyle) }
        }
        if (!mainBody) {
            Row(Modifier.testTag("post-reply-actions"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { index ->
                    val quote = index == 1
                    val label = if (quote) "引用" else "回复"
                    TextButton(
                        onClick = { onReply(post, quote) },
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
                            .semantics { contentDescription = "${label}第 ${post.lou} 楼" },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(if (quote) Icons.Filled.FormatQuote else Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        // 签名
        if (showEnd && showSignatures && sigBlocks.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Spacer(Modifier.height(6.dp))
            Column {
                sigBlocks.forEach { block -> RenderBlock(block, onImage, onJumpToFloor, baseBody) }
            }
        }
        if (showEnd && post.comments.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            val commentAccent = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(0.dp, 10.dp, 10.dp, 0.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .leadingAccent(commentAccent)
            ) {
                Column(
                    Modifier.weight(1f)
                        .padding(start = 14.dp, end = 11.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    post.comments.forEachIndexed { index, comment ->
                        Text(
                            formatAuthorName(comment.author),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        renderData?.comments?.getOrNull(index).orEmpty().forEach {
                            RenderBlock(it, onImage, onJumpToFloor, baseBody)
                        }
                        if (index != post.comments.lastIndex) {
                            Spacer(Modifier.height(8.dp))
                            Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 真实头像加载期间显示由作者名派生的圆形占位，保持文章作者行的尺寸。 */
@Composable
private fun AuthorAvatar(avatar: String, author: String, size: androidx.compose.ui.unit.Dp) {
    var loaded by remember(avatar) { mutableStateOf(false) }
    Box(
        modifier = Modifier.size(size).testTag("post-author-avatar"),
        contentAlignment = Alignment.Center
    ) {
        if (!loaded) {
            Surface(
                modifier = Modifier.size(size),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(author.take(Character.charCount(author.codePointAt(0))),
                        fontSize = if (size >= 40.dp) 15.sp else 13.sp,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (avatar.isNotBlank()) {
            AsyncImage(
                model = avatar,
                contentDescription = "作者头像",
                contentScale = ContentScale.Crop,
                onLoading = { loaded = false },
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier.size(size).clip(CircleShape)
                    .graphicsLayer { alpha = if (loaded) 1f else 0f }
            )
        }
    }
}

private enum class ContentImageState { Loading, Success, Error }

/** 渲染单个正文块。 */
@Composable
private fun RenderBlock(
    block: PostBlock,
    onImage: (String) -> Unit,
    onJumpToFloor: (Int) -> Unit,
    bodyStyle: TextStyle
) {
    when (block) {
        is PostBlock.Text -> {
            if (block.text.isBlank()) return
            Text(
                block.text,
                style = bodyStyle,
                fontWeight = if (block.bold) FontWeight.Bold else FontWeight.Normal,
                textDecoration = if (block.strike) TextDecoration.LineThrough else TextDecoration.None,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        is PostBlock.Code -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                SelectionContainer {
                    Text(
                        block.text,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is PostBlock.Link -> {
            val context = LocalContext.current
            Text(
                text = block.label,
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(block.url)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            }
                        )
                    }.onFailure {
                        Toast.makeText(context, "找不到可打开链接的应用", Toast.LENGTH_SHORT).show()
                    }
                },
                style = bodyStyle,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline
            )
        }
        is PostBlock.Img -> {
            if (block.url.isBlank()) return
            if (block.emote) {
                AsyncImage(
                    model = block.url,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                var retryKey by remember(block.url) { mutableStateOf(0) }
                    key(block.url, retryKey) {
                    var state by remember { mutableStateOf(ContentImageState.Loading) }
                    val loadedAlpha = rememberLoadedContentAlpha(state == ContentImageState.Success)
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                            .padding(vertical = 16.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f))
                            .padding(12.dp)
                    ) {
                        AsyncImage(
                            model = block.url,
                            contentDescription = if (state == ContentImageState.Success) "查看大图" else null,
                            contentScale = ContentScale.Fit,
                            onLoading = { state = ContentImageState.Loading },
                            onSuccess = { state = ContentImageState.Success },
                            onError = { state = ContentImageState.Error },
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                                .graphicsLayer { alpha = loadedAlpha.value }
                                .testTag(if (state == ContentImageState.Success) "post-image-loaded" else "post-image-pending")
                                .then(
                                    if (state == ContentImageState.Success) {
                                        Modifier.clickable { onImage(block.url) }
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                        when (state) {
                            ContentImageState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(96.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            }
                            ContentImageState.Error -> {
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { retryKey++ },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("图片加载失败，点按重试", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            }
                            ContentImageState.Success -> Unit
                        }
                    }
                }
            }
        }
        is PostBlock.Media -> {
            if (block.url.isBlank()) return
            val context = LocalContext.current
            val (title, hint, mimeType) = when (block.kind) {
                MediaKind.Video -> Triple("视频附件", "选择应用播放", "video/*")
                MediaKind.Audio -> Triple("音频附件", "选择应用播放", "audio/*")
                MediaKind.External -> Triple("媒体附件", "选择应用打开", "*/*")
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        runCatching {
                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(block.url), mimeType)
                            }
                            context.startActivity(
                                Intent.createChooser(openIntent, "选择打开方式")
                            )
                        }.onFailure {
                            Toast.makeText(context, "找不到可打开该附件的应用", Toast.LENGTH_SHORT).show()
                        }
                    },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(title, style = MaterialTheme.typography.labelLarge)
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        is PostBlock.VideoLink -> {
            val context = LocalContext.current
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .testTag("post-video-link")
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(block.url)).apply {
                                    addCategory(Intent.CATEGORY_BROWSABLE)
                                }
                            )
                        }.onFailure {
                            Toast.makeText(context, "找不到可打开视频的应用", Toast.LENGTH_SHORT).show()
                        }
                    },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null,
                                modifier = Modifier.size(23.dp))
                        }
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(block.label, style = MaterialTheme.typography.labelLarge)
                        Text("点按打开视频", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                    }
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null,
                        modifier = Modifier.size(20.dp))
                }
            }
        }
        is PostBlock.Table -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                block.rows.forEachIndexed { rowIndex, cells ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(9.dp),
                        color = if (rowIndex % 2 == 0) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
                        }
                    ) {
                        if (cells.size == 2) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    cells[0],
                                    modifier = Modifier.weight(1.8f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    cells[1],
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                cells.forEachIndexed { cellIndex, cell ->
                                    Text(
                                        cell,
                                        style = if (cellIndex == 0) {
                                            MaterialTheme.typography.bodyMedium
                                        } else {
                                            MaterialTheme.typography.bodySmall
                                        },
                                        color = if (cellIndex == 0) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        is PostBlock.Collapse -> {
            var expanded by rememberSaveable(block) { mutableStateOf(false) }
            val rotation = animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = tween(NgaMotion.StateMillis),
                label = "Collapsed post arrow"
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (expanded) "收起" else "展开"
                            ) { expanded = !expanded }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            block.title ?: "折叠内容",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(21.dp).graphicsLayer { rotationZ = rotation.value },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (expanded) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            block.blocks.forEach { RenderBlock(it, onImage, onJumpToFloor, bodyStyle) }
                        }
                    }
                }
            }
        }
        is PostBlock.ReplyTo -> {
            val floor = block.floor
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .then(
                        if (floor != null) Modifier.clickable(role = Role.Button,
                            onClickLabel = "跳转到第 ${floor} 楼") { onJumpToFloor(floor) } else Modifier
                    ),
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.46f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Row(
                    modifier = Modifier.heightIn(min = if (floor == null) 0.dp else 48.dp)
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "回复 @${formatAuthorName(block.refName)}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (floor != null) {
                        Text(
                            "#$floor",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        is PostBlock.Quote -> {
            val floor = block.floor
            val quoteAccent = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(0.dp, 12.dp, 12.dp, 0.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .leadingAccent(quoteAccent)
                    .then(
                        if (floor != null) Modifier.clickable(role = Role.Button,
                            onClickLabel = "跳转到第 ${floor} 楼") { onJumpToFloor(floor) } else Modifier
                    )
                    .testTag("post-quote")
            ) {
                Column(
                    Modifier.weight(1f)
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                ) {
                    val head = buildString {
                        append("回复")
                        if (block.refName != null) append(" @${block.refName}")
                        if (floor != null) append(" · #$floor")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(head, modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium)
                        if (floor != null) {
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null,
                                modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    block.blocks.forEach { RenderBlock(it, onImage, onJumpToFloor, bodyStyle) }
                }
            }
        }
    }
}

/** Draws a full-height leading rule without requesting intrinsic measurements from child layouts. */
private fun Modifier.leadingAccent(color: Color): Modifier = drawBehind {
    val strokeWidth = 3.dp.toPx()
    drawLine(
        color = color,
        start = Offset(strokeWidth / 2f, 0f),
        end = Offset(strokeWidth / 2f, size.height),
        strokeWidth = strokeWidth
    )
}

@Composable
internal fun PostErrorView(msg: String, onRetry: () -> Unit, onWebFallback: () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            msg.take(120),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("重新加载", style = MaterialTheme.typography.titleSmall)
        }
        TextButton(onClick = onWebFallback, modifier = Modifier.fillMaxWidth()) {
            Text("用网页版打开")
        }
    }
}

/**
 * 网页版回退：JSON 解析失败时，直接用 WebView 打开 NGA 原始帖子网页。
 */
@Composable
private fun WebPageView(url: String) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.blockNetworkImage = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                // 回退页沿用正常缓存，避免首次加载时额外清空共享 WebView 缓存。
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.userAgentString = NgaInterceptor.UA
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
            }
        },
        update = { w ->
            // Use a tag instead of comparing w.url: some compatibility domains redirect
            // to the main site, and comparing URLs would otherwise create a reload loop.
            if (w.tag != url) {
                w.tag = url
                w.loadUrl(url)
            }
        },
        onRelease = { w ->
            w.clearFocus()
            w.onPause()
            w.destroy()
        }
    )
}

/**
 * 全屏图片查看器：双指缩放、单指拖拽、双击放大/还原、未缩放时单击关闭。
 */
@Composable
internal fun ZoomableImageOverlay(url: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val latestClose by rememberUpdatedState(onClose)
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(Size.Zero) }
    var imageSize by remember(url) { mutableStateOf(Size.Zero) }
    var zoomJob by remember(url) { mutableStateOf<Job?>(null) }
    var zoomTarget by remember(url) { mutableFloatStateOf(1f) }

    fun boundOffset(candidate: Offset, atScale: Float): Offset {
        if (viewport.isEmpty() || imageSize.isEmpty() || atScale == 1f) return Offset.Zero
        val fit = minOf(viewport.width / imageSize.width, viewport.height / imageSize.height)
        val limitX = ((imageSize.width * fit * atScale - viewport.width) / 2f).coerceAtLeast(0f)
        val limitY = ((imageSize.height * fit * atScale - viewport.height) / 2f).coerceAtLeast(0f)
        return Offset(candidate.x.coerceIn(-limitX, limitX), candidate.y.coerceIn(-limitY, limitY))
    }

    fun zoomOffset(anchor: Offset, from: Offset, ratio: Float): Offset {
        val local = anchor - Offset(viewport.width / 2f, viewport.height / 2f)
        return local + (from - local) * ratio
    }

    LaunchedEffect(viewport, imageSize) {
        zoomJob?.cancel()
        offset = boundOffset(offset, scale)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged { viewport = it.toSize() }
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (imageSize.isEmpty()) return@detectTapGestures
                        val currentTarget = if (zoomJob?.isActive == true) zoomTarget else scale
                        zoomJob?.cancel()
                        val startScale = scale
                        val startOffset = boundOffset(offset, startScale)
                        val targetScale = if (currentTarget > 1.05f) 1f else 3f
                        zoomTarget = targetScale
                        fun applyScale(value: Float) {
                            offset = boundOffset(zoomOffset(tap, startOffset, value / startScale), value)
                            scale = value
                        }
                        if (scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
                            applyScale(targetScale)
                        } else {
                            zoomJob = scope.launch {
                                Animatable(startScale).animateTo(targetScale, tween(NgaMotion.StateMillis)) {
                                    applyScale(value)
                                }
                            }
                        }
                    },
                    onTap = { if (scale <= 1.05f && zoomJob?.isActive != true) latestClose() }
                )
            }
            .pointerInput(url) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (!imageSize.isEmpty()) {
                        zoomJob?.cancel()
                        val targetScale = (scale * zoom).coerceIn(1f, 5f)
                        val anchored = zoomOffset(centroid, boundOffset(offset, scale), targetScale / scale)
                        offset = boundOffset(anchored + pan, targetScale)
                        scale = targetScale
                    }
                }
            }
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val size = state.painter.intrinsicSize
                if (size.width.isFinite() && size.height.isFinite() && !size.isEmpty()) imageSize = size
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
        ) {
            Icon(Icons.Default.Close, contentDescription = "关闭", tint = Color.White)
        }
    }
}
