package com.qingyi5427.ngaqing.ui.discover

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingyi5427.ngaqing.ui.board.ForumArtwork
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.adaptive.LocalV8LayoutPolicy
import com.qingyi5427.ngaqing.ui.chrome.AppBottomBar
import com.qingyi5427.ngaqing.ui.chrome.EditorialPageTitle
import com.qingyi5427.ngaqing.ui.chrome.EditorialRootTopBar
import com.qingyi5427.ngaqing.ui.chrome.LocalRootNavigationRail
import com.qingyi5427.ngaqing.ui.chrome.rememberScrollDockState
import com.qingyi5427.ngaqing.ui.chrome.rootDockClearance
import com.qingyi5427.ngaqing.ui.design.NgaStatePanel
import com.qingyi5427.ngaqing.ui.util.formatAuthorName
import com.qingyi5427.ngaqing.ui.util.formatRelative
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiscoverScreen(
    nav: NavHostController,
    viewModel: DiscoverViewModel = hiltViewModel(),
    guest: Boolean = false
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteBoards.collectAsStateWithLifecycle()
    val policy = LocalV8LayoutPolicy.current
    val hasDock = !LocalRootNavigationRail.current
    val dockState = rememberScrollDockState()
    // Each layout keeps its own position while the same destination changes width.
    val narrowListState = rememberLazyListState()
    val wideDiscussionListState = rememberLazyListState()
    val wideContextListState = rememberLazyListState()
    val bottom = if (hasDock) rootDockClearance() else 24.dp
    val pagePadding = when {
        policy.availableWidthDp >= 840f -> 34.dp
        policy.mediumComfortTypography -> 30.dp
        else -> 20.dp
    }
    Box(
            Modifier.fillMaxSize()
                .then(if (hasDock) Modifier.nestedScroll(dockState.nestedScrollConnection) else Modifier)
                .then(if (hasDock) Modifier else Modifier.navigationBarsPadding())
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            )) {
                val date = remember { SimpleDateFormat("M 月 d 日 EEEE", Locale.CHINA).format(Date()) }
                EditorialRootTopBar(nav, Routes.DISCOVER, date,
                    Modifier.padding(horizontal = pagePadding))
                when (val current = state) {
                    DiscoverState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is DiscoverState.Error -> NgaStatePanel(
                        "发现页加载失败", discoverErrorText(current.message), "重试", viewModel::refresh
                    )
                    is DiscoverState.Ready -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        val wide = policy.homeTwoRegions && maxWidth >= 680.dp
                        val browseOtherBoards = current.discussionRestricted()
                        val login: (() -> Unit)? = if (guest && browseOtherBoards) {
                            { nav.navigate(Routes.LOGIN) }
                        } else null
                        val openDiscussions = {
                            val board = current.discussionBoard
                            nav.navigate(if (board == null || browseOtherBoards) Routes.BOARDS
                                else Routes.threadRoute(board.fid, board.name, board.stid))
                        }
                        val onDiscussion: (ThreadItem) -> Unit = { item ->
                            val board = current.discussionBoard
                            if (wide && board != null) {
                                nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid))
                                nav.navigate(Routes.postRoute(item.tid))
                            } else {
                                nav.navigate(Routes.discussionRoute(item.tid, board))
                            }
                        }
                        if (wide) {
                            Column(Modifier.fillMaxSize()) {
                                DiscoverMasthead(policy.mediumComfortTypography,
                                    onSearch = { nav.navigate(Routes.searchRoute(null)) },
                                    modifier = Modifier.padding(horizontal = pagePadding))
                                Row(Modifier.fillMaxSize().padding(horizontal = pagePadding),
                                    horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                    LazyColumn(Modifier.weight(0.58f).fillMaxHeight(),
                                        state = wideDiscussionListState,
                                        contentPadding = PaddingValues(bottom = bottom)) {
                                        discussionSection(current, policy.mediumComfortTypography, openDiscussions,
                                            viewModel::refresh, onDiscussion, login)
                                    }
                                    LazyColumn(Modifier.weight(0.42f).fillMaxHeight(),
                                        state = wideContextListState,
                                        contentPadding = PaddingValues(bottom = bottom)) {
                                        item { BoardSection(favorites.ifEmpty { current.boards }.take(4),
                                            favoriteBased = favorites.isNotEmpty(), fourColumns = false,
                                            onOpen = { board -> nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid)) },
                                            onAll = { nav.navigate(Routes.BOARDS) }) }
                                        if (current.boardError != null) item {
                                            InlineState(discoverErrorText(current.boardError), viewModel::refresh)
                                        }
                                        item { ContinueReading(history.firstOrNull(),
                                            onOpen = { tid -> nav.navigate(Routes.postRoute(tid)) },
                                            onHistory = { nav.navigate(Routes.HISTORY) }) }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize().testTag("discover-list"),
                                state = narrowListState,
                                contentPadding = PaddingValues(start = pagePadding,
                                    end = pagePadding, bottom = bottom)) {
                                item { DiscoverMasthead(policy.mediumComfortTypography,
                                    onSearch = { nav.navigate(Routes.searchRoute(null)) }) }
                                item { BoardSection(favorites.ifEmpty { current.boards }.take(4),
                                    favoriteBased = favorites.isNotEmpty(),
                                    fourColumns = maxWidth >= 360.dp && maxWidth < 600.dp &&
                                        LocalDensity.current.fontScale < 1.3f,
                                    onOpen = { board -> nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid)) },
                                    onAll = { nav.navigate(Routes.BOARDS) }) }
                                if (current.boardError != null) item {
                                    InlineState(discoverErrorText(current.boardError), viewModel::refresh)
                                }
                                item { ContinueReading(history.firstOrNull(),
                                    onOpen = { tid -> nav.navigate(Routes.postRoute(tid)) },
                                    onHistory = { nav.navigate(Routes.HISTORY) }) }
                                discussionSection(current, policy.mediumComfortTypography, openDiscussions,
                                    viewModel::refresh, onDiscussion, login)
                            }
                        }
                    }
                }
            }
            if (hasDock) Box(Modifier.align(Alignment.BottomCenter)) {
                AppBottomBar(nav, Routes.DISCOVER, visible = dockState.visible)
            }
    }
}

private fun DiscoverState.Ready.discussionRestricted() =
    discussions.isEmpty() && discussionError?.contains("HTTP 403", ignoreCase = true) == true

@Composable
private fun DiscussionStatus(state: DiscoverState.Ready, onRefresh: () -> Unit, login: (() -> Unit)?) {
    val message = when {
        state.discussionLoading && state.fromCache -> "正在更新，先显示缓存内容"
        state.discussionLoading -> if (state.discussions.isEmpty()) "正在加载讨论…" else "正在更新讨论…"
        state.fromCache && state.discussions.isNotEmpty() ->
            "离线缓存" + if (state.cachedAt > 0) " · ${formatRelative(state.cachedAt)}更新" else ""
        state.discussions.isNotEmpty() && state.discussionError != null -> "刷新失败 · 仍显示上次的讨论"
        state.discussions.isEmpty() -> {
            val error = state.discussionError
            val detail = if (state.discussionRestricted()) {
                val name = state.discussionBoard?.name?.takeIf { it.isNotBlank() } ?: "该版块"
                "暂时无法访问「$name」的讨论。"
            } else discoverErrorText(error ?: "暂无讨论")
            InlineState(detail, onRefresh, login)
            return
        }
        else -> return
    }
    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun DiscoverMasthead(comfortable: Boolean, onSearch: () -> Unit,
    modifier: Modifier = Modifier) {
    val searchLabel = "搜索主题与版块"
    val effectiveWidth = LocalV8LayoutPolicy.current.availableWidthDp / LocalDensity.current.fontScale
    Row(modifier.fillMaxWidth().padding(vertical = if (comfortable) 10.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        EditorialPageTitle("发现", compact = effectiveWidth < 210f)
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onSearch)
            .semantics { contentDescription = searchLabel }
            .heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Icon(Icons.Filled.Search, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            if (effectiveWidth >= 210f) Text(if (effectiveWidth >= 320f) searchLabel else "搜索",
                modifier = Modifier.clearAndSetSemantics {},
                fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionHeading(
    title: String, action: String, onAction: () -> Unit,
    onRefresh: (() -> Unit)? = null, refreshing: Boolean = false
) {
    val policy = LocalV8LayoutPolicy.current
    val comfortable = policy.mediumComfortTypography
    val actionsWidth = if (onRefresh == null) 25.dp else 73.dp
    val stacked = with(LocalDensity.current) {
        // Both strings are four CJK glyphs. Keep room for the action and refresh icons.
        policy.availableWidthDp.dp - 40.dp < 18.sp.toDp() * title.length +
            13.sp.toDp() * action.length + actionsWidth
    }
    @Composable fun Title(modifier: Modifier) {
        Text(title, fontSize = if (comfortable) 19.sp else 18.sp,
            lineHeight = if (comfortable) 28.sp else 25.sp,
            color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold,
            modifier = modifier.semantics { heading() })
    }
    if (stacked) Title(Modifier.padding(top = 12.dp))
    Row(Modifier.fillMaxWidth().padding(top = when {
        stacked -> 0.dp
        policy.availableWidthDp >= 840f -> 6.dp
        else -> 10.dp
    }, bottom = if (comfortable) 6.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (stacked) Spacer(Modifier.weight(1f)) else Title(Modifier.weight(1f))
        if (onRefresh != null) {
            IconButton(onClick = onRefresh, enabled = !refreshing) {
                if (refreshing) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Refresh, contentDescription = "刷新讨论", modifier = Modifier.size(19.dp))
            }
        }
        Row(Modifier.clickable(role = Role.Button, onClick = onAction).heightIn(min = 48.dp)
            .padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(action, fontSize = 13.sp,
                lineHeight = if (comfortable) 18.sp else 16.sp,
                color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun ContinueReading(history: HistoryEntity?, onOpen: (String) -> Unit, onHistory: () -> Unit) {
    val policy = LocalV8LayoutPolicy.current
    val comfortable = policy.mediumComfortTypography
    if (history == null) {
        val compact = policy.availableWidthDp / LocalDensity.current.fontScale < 240f
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onHistory).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Book, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            if (!compact) Text("读过的帖子会出现在这里", modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text("阅读记录", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            if (compact) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        return
    }
    SectionHeading("继续阅读", "阅读记录", onHistory)
    val wide = policy.availableWidthDp >= 840f
    val shape = RoundedCornerShape(if (comfortable) 20.dp else 19.dp)
    Box(Modifier.fillMaxWidth().heightIn(min = if (comfortable) 152.dp else 124.dp)
        .shadow(3.dp, shape, ambientColor = Color(0x30385D90), spotColor = Color(0x20385D90))
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xFF233B63), Color(0xFF365885), Color(0xFF446496))))
        .clickable(role = Role.Button, onClickLabel = "继续阅读") { onOpen(history.tid) }) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.align(Alignment.BottomEnd).offset(x = 47.dp, y = 78.dp)
                .rotate(24f).size(206.dp)
                .border(23.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(52.dp)))
        }
        Column(Modifier.fillMaxWidth().padding(if (comfortable) 20.dp else 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Book, contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(17.dp))
                Text(if (history.lastFloor > 0) "上次读到" else "最近阅读",
                    fontSize = 12.sp, lineHeight = 16.sp, color = Color.White,
                    modifier = Modifier.padding(start = 7.dp))
                if (history.lastFloor > 0) Text("第 ${history.lastFloor} 楼",
                    modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp,
                    lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
            Text(history.title.ifBlank { "（无标题）" },
                fontSize = if (comfortable) 21.sp else if (wide) 18.sp else 20.sp,
                lineHeight = if (comfortable) 30.sp else if (wide) 26.sp else 28.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = Color.White, modifier = Modifier.padding(top = if (wide) 12.dp else 11.dp))
            Row(Modifier.fillMaxWidth().padding(top = if (wide) 10.dp else 8.dp),
                horizontalArrangement = Arrangement.End) {
                Text("继续阅读  →", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    lineHeight = if (comfortable) 16.sp else 14.sp,
                    color = Color.White)
            }
        }
    }
}

@Composable
private fun BoardSection(
    boards: List<Board>, favoriteBased: Boolean, fourColumns: Boolean,
    onOpen: (Board) -> Unit, onAll: () -> Unit
) {
    val comfortable = LocalV8LayoutPolicy.current.mediumComfortTypography
    SectionHeading(if (favoriteBased) "常逛版块" else "浏览版块", "全部版块", onAll)
    val columns = when {
        fourColumns -> 4
        LocalV8LayoutPolicy.current.availableWidthDp / LocalDensity.current.fontScale < 250f -> 1
        else -> 2
    }
    boards.chunked(columns).forEach { row ->
        val hasDescriptions = row.any { it.info.isNotBlank() }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { board ->
                Surface(onClick = { onOpen(board) }, modifier = Modifier.weight(1f)
                    .heightIn(min = if (fourColumns) 96.dp else if (comfortable) 88.dp else 63.dp)
                    .testTag("discover-board-card-${board.fid}"),
                    shape = RoundedCornerShape(15.dp), color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    val icon: @Composable () -> Unit = {
                        val size = Modifier.size(if (fourColumns) 34.dp else 30.dp)
                            .testTag("discover-board-icon-${board.fid}")
                        ForumArtwork(board.iconUrl, size)
                    }
                    if (fourColumns) {
                        // An empty line and a CJK subtitle have different font metrics.
                        // Anchor the icon instead of measuring or fabricating missing text.
                        Column(Modifier.fillMaxWidth().heightIn(min = 96.dp)
                            .padding(start = 3.dp, end = 3.dp, top = 12.dp,
                                bottom = if (hasDescriptions) 8.dp else 12.dp)
                            .testTag("discover-board-content-${board.fid}"),
                            verticalArrangement = if (hasDescriptions) Arrangement.Top else Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            icon()
                            Text(board.name, modifier = Modifier.padding(top = 5.dp),
                                fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1,
                                fontWeight = FontWeight.Medium,
                                overflow = TextOverflow.Ellipsis)
                            if (board.info.isNotBlank()) Text(board.info,
                                fontSize = 11.sp, lineHeight = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().padding(horizontal = if (comfortable) 18.dp else 11.dp,
                            vertical = if (comfortable) 15.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (comfortable) 13.dp else 9.dp)) {
                            icon()
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(board.name, fontSize = if (comfortable) 15.sp else 14.sp,
                                    lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (board.info.isNotBlank()) Text(board.info,
                                    fontSize = if (comfortable) 12.sp else 11.sp,
                                    lineHeight = if (comfortable) 16.sp else 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(if (comfortable) 17.dp else 13.dp))
                        }
                    }
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun LazyListScope.discussionSection(
    state: DiscoverState.Ready, comfortable: Boolean, onAll: () -> Unit, onRefresh: () -> Unit,
    onOpen: (ThreadItem) -> Unit, login: (() -> Unit)?
) {
    item(key = "discussion-heading") {
        Column {
            SectionHeading("正在讨论", if (state.discussionRestricted()) "其他版块" else "查看全部",
                onAll, onRefresh.takeIf { state.discussions.isNotEmpty() }, state.discussionLoading)
            DiscussionStatus(state, onRefresh, login)
        }
    }
    val topics = state.discussions.asSequence().filter { it.tid.isNotBlank() }
        .distinctBy { it.tid }.take(16).toList()
    itemsIndexed(topics, key = { _, row -> "discussion:${row.tid}" }, contentType = { _, _ -> "discussion" }) { index, item ->
        val edge = when {
            topics.size == 1 -> Modifier.clip(RoundedCornerShape(16.dp))
            index == 0 -> Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            index == topics.lastIndex -> Modifier.clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            else -> Modifier
        }
        Column(edge.background(MaterialTheme.colorScheme.surface)) {
            DiscussionRow(item, comfortable) { onOpen(item) }
            if (index < topics.lastIndex) HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

private val discussionPalette = listOf(
    Color(0xFFDEEBFF) to Color(0xFF30578F),
    Color(0xFFFFE5DD) to Color(0xFF8C4435),
    Color(0xFFE8DFF7) to Color(0xFF644591),
    Color(0xFFDCEFE5) to Color(0xFF28604B)
)

@Composable
private fun DiscussionRow(item: ThreadItem, comfortable: Boolean, onOpen: () -> Unit) {
    val color = discussionPalette[(item.tid.hashCode() and Int.MAX_VALUE) % discussionPalette.size]
    val author = remember(item.author) { formatAuthorName(item.author).ifBlank { "匿名" } }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen)
        .padding(horizontal = if (comfortable) 18.dp else 14.dp,
            vertical = if (comfortable) 17.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (comfortable) 14.dp else 10.dp),
        verticalAlignment = Alignment.Top) {
        Box(Modifier.size(if (comfortable) 34.dp else 30.dp)
            .background(color.first, CircleShape), contentAlignment = Alignment.Center) {
            Text(author.take(Character.charCount(author.codePointAt(0))),
                fontSize = if (comfortable) 14.sp else 12.sp,
                lineHeight = if (comfortable) 18.sp else 16.sp,
                fontWeight = FontWeight.SemiBold, color = color.second)
        }
        Column(Modifier.weight(1f)) {
            Text(item.subject.ifBlank { "（无标题）" },
                fontSize = if (comfortable) 16.sp else 15.sp,
                lineHeight = if (comfortable) 23.sp else 22.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$author · ${formatRelative(item.lastPostDate)}",
                    fontSize = 12.sp, lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(12.dp))
                Text(" ${item.replies}", fontSize = 12.sp, lineHeight = 16.sp,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "${item.replies} 条回复" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun InlineState(message: String, retry: (() -> Unit)? = null, login: (() -> Unit)? = null) {
    Surface(shape = RoundedCornerShape(15.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (login != null) Button(onClick = login) { Text("登录 NGA") }
                if (retry != null) TextButton(onClick = retry) { Text("重试") }
            }
        }
    }
}

/** Keep transport diagnostics out of the public home page while retaining retry. */
internal fun discoverErrorText(message: String): String {
    val networkFailure = listOf("unable to resolve host", "unknownhostexception",
        "failed to connect", "sockettimeoutexception", "timeout")
        .any { message.contains(it, ignoreCase = true) }
    return if (networkFailure) "当前无法连接 NGA，请检查网络后重试" else message
}
