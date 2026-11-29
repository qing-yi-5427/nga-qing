package com.qingyi5427.ngaqing.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    LaunchedEffect(state is SearchUiState.Loading) {
        if (state is SearchUiState.Loading) listState.requestScrollToItem(0)
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480 ||
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val submit: () -> Unit = {
        viewModel.search(query, fid.takeIf { searchBoard }, stid.takeIf { searchBoard })
        keyboardController?.hide()
        Unit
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
            onValueChange = { query = it },
            placeholder = { Text(if (searchBoard) "搜索版内主题" else "搜索主题或版块") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            viewModel.search("", fid, stid)
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "清除搜索内容")
                        }
                    }
                    IconButton(onClick = submit, enabled = query.isNotBlank()) {
                        Icon(Icons.Filled.Search, contentDescription = "搜索")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().testTag("search-field")
        )
        }
        if (hasBoard) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                FilterChip(
                    selected = searchBoard,
                    onClick = {
                        if (!searchBoard) {
                            searchBoard = true
                            viewModel.search(query, fid, stid)
                        }
                    },
                    label = { Text(scopeName?.takeIf { it.isNotBlank() } ?: "当前版块", maxLines = 1,
                        overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                )
                FilterChip(
                    selected = !searchBoard,
                    onClick = {
                        if (searchBoard) {
                            searchBoard = false
                            viewModel.search(query)
                        }
                    },
                    label = { Text("全站") }
                )
            }
        }
        if (!searchBoard) {
            DirectorySearchResults(query, nav, viewModel, searchWithinMatches = state is SearchUiState.Error)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f)) {
            when (val current = state) {
                is SearchUiState.Empty -> SearchHint()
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
                                Text("已显示 ${current.threads.size} 篇讨论",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp))
                            }
                            if (current.fromCache) {
                                item(key = "offline-banner", contentType = "offline-banner") {
                                    Text(
                                        "当前显示离线搜索结果",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 20.dp, vertical = 12.dp)
                                    )
                                }
                            }
                            items(
                                current.threads,
                                key = { it.tid },
                                contentType = { "search-result" }
                            ) { thread ->
                                SearchResultRow(thread) { nav.navigate(Routes.postRoute(thread.tid)) }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(start = 16.dp)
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
    searchWithinMatches: Boolean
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
                Text(if (searchWithinMatches) "在匹配版块中搜索" else "匹配版块",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp))
                LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matches, key = { it.stid?.let { id -> "stid:$id" } ?: "fid:${it.fid}" }) { board ->
                        AssistChip(
                            onClick = {
                                val route = if (searchWithinMatches) {
                                    Routes.searchRoute(board.fid, board.stid, board.name, query.trim())
                                } else Routes.threadRoute(board.fid, board.name, board.stid)
                                nav.navigate(route)
                            },
                            modifier = if (searchWithinMatches) {
                                Modifier.semantics { contentDescription = "在${board.name}搜索" }
                            } else Modifier,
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
private fun SearchHint() {
    SearchMessage("搜索主题", "输入关键词，按键盘搜索键开始。")
}

@Composable
private fun SearchResultRow(item: ThreadItem, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(
            item.subject.ifBlank { "（无标题）" },
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${item.forumName.ifBlank { formatAuthorName(item.author) }} · ${item.replies} 回复 · ${formatRelative(item.postDate)}",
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
