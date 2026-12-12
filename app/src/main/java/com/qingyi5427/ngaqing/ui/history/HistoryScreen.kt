package com.qingyi5427.ngaqing.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import java.util.Calendar
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.chrome.AppTopBar
import com.qingyi5427.ngaqing.ui.design.NgaStatePanel
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer
import com.qingyi5427.ngaqing.ui.search.LocalFilterField
import com.qingyi5427.ngaqing.ui.util.formatRelative
import com.qingyi5427.ngaqing.ui.util.formatAuthorName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(nav: NavHostController, viewModel: HistoryViewModel = hiltViewModel()) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<HistoryEntity?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var selectedSort by rememberSaveable { mutableStateOf(HistorySort.RECENT) }
    LaunchedEffect(viewModel) {
        viewModel.setQuery(query)
        viewModel.setSort(selectedSort)
    }
    val listState = rememberLazyListState()
    fun changeQuery(text: String) {
        query = text
        viewModel.setQuery(text)
        listState.requestScrollToItem(0)
    }

    SwipeBackContainer(onBack = { nav.popBackStack() }) {
        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding().navigationBarsPadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
            AppTopBar(
                title = "浏览历史",
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { searchOpen = true }) {
                        Icon(Icons.Filled.Search, contentDescription = "搜索浏览历史",
                            tint = if (query.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface)
                    }
                    if (history.isNotEmpty() && query.isBlank()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "清空历史")
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "排序")
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf(
                                HistorySort.RECENT to "按浏览时间",
                                HistorySort.TITLE to "按标题",
                                HistorySort.AUTHOR to "按作者"
                            ).forEach { (sort, label) ->
                                DropdownMenuItem(text = { Text(label, color = if (selectedSort == sort)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                                    modifier = Modifier.semantics { selected = selectedSort == sort }, onClick = {
                                    selectedSort = sort
                                    viewModel.setSort(sort)
                                    listState.requestScrollToItem(0)
                                    sortMenu = false
                                })
                            }
                        }
                    }
                }
            )
            if (query.isNotBlank()) {
                TextButton(onClick = { changeQuery("") },
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp)) {
                    Text("清除搜索：$query", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (history.isEmpty()) {
                NgaStatePanel(
                    title = if (query.isNotBlank()) "没有匹配的记录" else "还没有浏览记录",
                    description = if (query.isNotBlank()) "试试更短的关键词。"
                    else "打开帖子后会自动记录，并在下次继续上次阅读位置。"
                )
            } else {
                val groups = remember(history, selectedSort) {
                    if (selectedSort == HistorySort.RECENT) groupHistory(history)
                    else linkedMapOf("全部记录" to history)
                }
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 4.dp)) {
                    groups.forEach { (label, groupItems) ->
                        item(key = "header:$label", contentType = "history-header") {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 20.dp, vertical = 15.dp)
                            )
                        }
                    items(groupItems, key = { it.tid }, contentType = { "history-row" }) { item ->
                        val dismiss = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    pendingRemoval = item
                                }
                                false
                            }
                        )
                        SwipeToDismissBox(
                            state = dismiss,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                if (dismiss.targetValue == SwipeToDismissBoxValue.EndToStart) Box(
                                    Modifier.fillMaxSize()
                                        .background(MaterialTheme.colorScheme.errorContainer)
                                        .padding(end = 22.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text("删除", color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        ) {
                            HistoryRow(
                                item,
                                onClick = { nav.navigate(Routes.postRoute(item.tid)) },
                                onDelete = { pendingRemoval = item }
                            )
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(start = 20.dp)
                        )
                    }
                    }
                }
            }
        }
    }

    if (searchOpen) {
        AlertDialog(
            onDismissRequest = { searchOpen = false },
            shape = RoundedCornerShape(12.dp),
            title = { Text("搜索浏览历史") },
            text = {
                LocalFilterField(
                    value = query,
                    onValueChange = ::changeQuery,
                    onDone = { searchOpen = false }
                )
            },
            confirmButton = { TextButton(onClick = { searchOpen = false }) { Text("完成") } },
            dismissButton = { TextButton(onClick = {
                changeQuery("")
                searchOpen = false
            }) { Text("清除") } }
        )
    }

    pendingRemoval?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            shape = RoundedCornerShape(12.dp),
            title = { Text("删除这条浏览记录？") },
            text = {
                Column {
                    Text(item.title.ifBlank { "（无标题）" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("将一并清除阅读位置和已读标记，收藏会保留。")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoval = null
                    viewModel.remove(item.tid)
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("取消") } }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = RoundedCornerShape(12.dp),
            title = { Text("清空浏览历史？") },
            text = { Text("阅读位置也会一起清除，此操作无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    viewModel.clear()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } }
        )
    }
}

internal fun groupHistory(rows: List<HistoryEntity>, now: Calendar = Calendar.getInstance()): Map<String, List<HistoryEntity>> {
    val date = now.clone() as Calendar
    val year = date.get(Calendar.YEAR)
    date.set(Calendar.HOUR_OF_DAY, 0)
    date.set(Calendar.MINUTE, 0)
    date.set(Calendar.SECOND, 0)
    date.set(Calendar.MILLISECOND, 0)
    val today = date.timeInMillis
    date.add(Calendar.DAY_OF_MONTH, -1)
    val yesterday = date.timeInMillis
    return rows.groupBy { row ->
        when {
            row.lastVisited >= today -> "今天"
            row.lastVisited >= yesterday -> "昨天"
            else -> {
                date.timeInMillis = row.lastVisited
                val visitYear = date.get(Calendar.YEAR)
                val month = date.get(Calendar.MONTH) + 1
                if (year == visitYear) "${month}月" else "${visitYear}年${month}月"
            }
        }
    }
}

@Composable
private fun HistoryRow(item: HistoryEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    val title = item.title.ifBlank { "（无标题）" }
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).clickable(onClick = onClick)
                .heightIn(min = 72.dp)
                .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 16.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildList {
                    if (item.lastFloor > 0) add("读到 ${item.lastFloor} 楼")
                    add(formatRelative(item.lastVisited))
                    if (item.author.isNotBlank()) add(formatAuthorName(item.author))
                }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.padding(end = 8.dp)) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "删除浏览记录 $title")
        }
    }
}
