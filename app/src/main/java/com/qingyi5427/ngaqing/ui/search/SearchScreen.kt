package com.qingyi5427.ngaqing.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.board.ForumArtwork
import com.qingyi5427.ngaqing.ui.chrome.AppTopBar
import com.qingyi5427.ngaqing.ui.design.NgaStatePanel
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer
import com.qingyi5427.ngaqing.ui.util.formatRelative
import com.qingyi5427.ngaqing.ui.util.formatAuthorName

@Composable
fun SearchScreen(
    nav: NavHostController,
    fid: String?,
    stid: String?,
    viewModel: SearchViewModel = hiltViewModel(),
    scopeName: String? = null,
    initialQuery: String? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initialQuery.orEmpty()) }
    val hasBoard = !fid.isNullOrBlank() || !stid.isNullOrBlank()
    var searchBoard by rememberSaveable(fid, stid) { mutableStateOf(hasBoard) }
    LaunchedEffect(viewModel, initialQuery) {
        if (searchBoard && !initialQuery.isNullOrBlank() && query == initialQuery &&
            viewModel.uiState.value is SearchUiState.Empty) {
            viewModel.search(initialQuery, fid, stid)
        }
    }
    val listState = rememberLazyListState()
    val fieldFocus = remember { FocusRequester() }
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered && query.isEmpty() && state is SearchUiState.Empty) fieldFocus.requestFocus()
        entered = true
    }
    LaunchedEffect(state is SearchUiState.Loading) {
        if (state is SearchUiState.Loading) listState.requestScrollToItem(0)
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480 ||
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val submit: () -> Unit = {
        if (query.isNotBlank()) {
            viewModel.search(query, fid.takeIf { searchBoard }, stid.takeIf { searchBoard })
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }
    SwipeBackContainer(onBack = { nav.popBackStack() }) {
        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding().navigationBarsPadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
        AppTopBar(
            title = if (searchBoard) "版内搜索" else "全站搜索",
            navigationIcon = {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            }
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp,
            vertical = if (compactHeight) 4.dp else 12.dp)
            .testTag("search-field-shell")) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                viewModel.onQueryEdited(it)
            },
            placeholder = { Text(if (searchBoard) "搜索版内主题" else "搜索主题或版块",
                maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            viewModel.search("", fid, stid)
                            fieldFocus.requestFocus()
                            keyboardController?.show()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "清除搜索内容")
                        }
                    }
                    IconButton(onClick = submit, enabled = query.isNotBlank() && state !is SearchUiState.Loading) {
                        Icon(Icons.Filled.Search, contentDescription = "搜索",
                            tint = if (query.isNotBlank() && state !is SearchUiState.Loading)
                                MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus).testTag("search-field")
        )
        }
        if (hasBoard) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = searchBoard,
                    leadingIcon = if (searchBoard) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                    onClick = {
                        if (!searchBoard) {
                            searchBoard = true
                            if (query.isNotBlank()) submit()
                        }
                    },
                    label = { Text(scopeName?.takeIf { it.isNotBlank() } ?: "当前版块", maxLines = 1,
                        overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp).heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = !searchBoard,
                    leadingIcon = if (!searchBoard) { { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) } } else null,
                    onClick = {
                        if (searchBoard) {
                            searchBoard = false
                            if (query.isNotBlank()) submit()
                        }
                    },
                    label = { Text("全站", maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        if (!searchBoard) {
            DirectorySearchResults(query, nav, viewModel, searchWithinMatches = state is SearchUiState.Error,
                compact = compactHeight)
        }
        if (state !is SearchUiState.Empty) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f)) {
            when (val current = state) {
                is SearchUiState.Empty -> SearchHint(searchBoard, query.isNotBlank())
                is SearchUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is SearchUiState.Error -> SearchError(current.msg, viewModel::retry)
                is SearchUiState.Success -> {
                    if (current.threads.isEmpty()) {
                        SearchMessage("没有找到相关主题", "试试更短的关键词，或检查当前搜索范围。")
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), state = listState,
                            contentPadding = PaddingValues(vertical = 4.dp)) {
                            item(key = "result-summary", contentType = "result-summary") {
                                SearchSummary(current.threads.size, current.fromCache)
                            }
                            items(
                                current.threads,
                                key = { "thread:${it.tid}" },
                                contentType = { "search-result" }
                            ) { thread ->
                                SearchResultRow(thread) { nav.navigate(Routes.postRoute(thread.tid)) }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            if (current.hasMore) {
                                item(key = "search-more") {
                                    SearchMoreRow(current, viewModel::loadMore)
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

@Composable
private fun DirectorySearchResults(
    query: String,
    nav: NavHostController,
    viewModel: SearchViewModel,
    searchWithinMatches: Boolean,
    compact: Boolean
) {
    val directory by viewModel.boardDirectory.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.loadBoardDirectory() }
    when (val current = directory) {
        BoardDirectoryState.Loading -> Unit
        BoardDirectoryState.Unavailable -> if (query.isNotBlank()) {
            TextButton(onClick = viewModel::loadBoardDirectory, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text("版块目录加载失败 · 重试")
            }
        }
        is BoardDirectoryState.Ready -> {
            val matches = remember(current.groups, query) { matchBoards(current.groups, query) }
            if (matches.isNotEmpty()) {
                if (!compact || searchWithinMatches) Text(if (searchWithinMatches) "在匹配版块中搜索" else "匹配版块",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
                val matchesState = rememberSaveable(query, saver = LazyListState.Saver) { LazyListState() }
                LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
                    state = matchesState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matches, key = { it.stid?.let { id -> "stid:$id" } ?: "fid:${it.fid}" }) { board ->
                        AssistChip(
                            onClick = {
                                val route = if (searchWithinMatches) {
                                    Routes.searchRoute(board.fid, board.stid, board.name, query.trim())
                                } else Routes.threadRoute(board.fid, board.name, board.stid)
                                nav.navigate(route)
                            },
                            modifier = Modifier.widthIn(max = 256.dp).heightIn(min = 48.dp).semantics {
                                contentDescription = if (searchWithinMatches) "在${board.name}搜索"
                                    else "打开版块${board.name}"
                            },
                            leadingIcon = { ForumArtwork(board.iconUrl, Modifier.size(20.dp)) },
                            label = { Text(board.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchMoreRow(state: SearchUiState.Success, onLoadMore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.loadingMore) {
            CircularProgressIndicator()
        } else {
            state.moreError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onLoadMore) {
                Text(if (state.moreError == null) "加载更多" else "重试加载更多")
            }
        }
    }
}

@Composable
private fun SearchHint(searchBoard: Boolean, hasQuery: Boolean) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(when {
                hasQuery -> "按键盘搜索键，或点放大镜查找主题。"
                searchBoard -> "输入关键词，在当前版块查找主题。"
                else -> "输入关键词，按搜索键查找主题。"
            }, style = MaterialTheme.typography.bodyMedium, color = tint)
        }
        if (!searchBoard && !hasQuery) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Forum, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text("输入版块名或编号，直接打开匹配的版块。", style = MaterialTheme.typography.bodyMedium,
                color = tint)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun SearchSummary(count: Int, offline: Boolean) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("已显示 $count 篇讨论", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
        if (offline) Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.CloudOff, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text("当前显示离线搜索结果", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SearchResultRow(item: ThreadItem, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            item.subject.ifBlank { "（无标题）" },
            style = MaterialTheme.typography.titleMedium,
            maxLines = if (LocalDensity.current.fontScale >= 1.3f) 3 else 2,
            overflow = TextOverflow.Ellipsis
        )
        val author = formatAuthorName(item.author)
        val source = if (item.forumName.isBlank() || item.forumName == author) author
            else "${item.forumName} · $author"
        Text(
            "$source · ${item.replies} 回复 · ${formatRelative(item.postDate)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun SearchError(message: String, retry: () -> Unit) {
    SearchMessage("搜索失败", message, retry)
}

@Composable
private fun SearchMessage(title: String, detail: String, retry: (() -> Unit)? = null) {
    NgaStatePanel(title, detail, actionLabel = if (retry == null) null else "重试", onAction = retry)
}
