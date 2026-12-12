package com.qingyi5427.ngaqing.ui.settings

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import android.text.format.Formatter
import coil.imageLoader
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.ReadingDockMode
import com.qingyi5427.ngaqing.ui.chrome.AppTopBar
import com.qingyi5427.ngaqing.ui.gesture.SwipeBackContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: NavHostController, viewModel: SettingsViewModel = hiltViewModel()) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val ngaDomain by viewModel.ngaDomain.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blacklistUsers.collectAsStateWithLifecycle()
    val blockedKeywords by viewModel.blacklistKeywords.collectAsStateWithLifecycle()
    val readingTextScale by viewModel.readingTextScale.collectAsStateWithLifecycle()
    val readingLineSpacing by viewModel.readingLineSpacing.collectAsStateWithLifecycle()
    val showSignatures by viewModel.showSignatures.collectAsStateWithLifecycle()
    val readingDockMode by viewModel.readingDockMode.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeUid by viewModel.activeUid.collectAsStateWithLifecycle()
    val accountBusy by viewModel.accountBusy.collectAsStateWithLifecycle()
    val accountIssue by viewModel.accountIssue.collectAsStateWithLifecycle()
    var userInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var confirmLogout by remember { mutableStateOf(false) }
    var removeUid by remember(activeUid) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val pageMargin = if (LocalConfiguration.current.screenWidthDp < 600) 20.dp else 32.dp

    SwipeBackContainer(onBack = { nav.popBackStack() }) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding().imePadding()) {
        AppTopBar(
            title = "设置",
            navigationIcon = {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            actions = {
                TextButton(onClick = {
                    focus.clearFocus()
                    listState.requestScrollToItem(ACCOUNT_SECTION_INDEX)
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("账号管理") }
            }
        )
        if (accountBusy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.weight(1f),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = pageMargin, end = pageMargin, bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item {
                SettingSection("外观") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                            FilterChip(
                                selected = theme == mode,
                                onClick = { viewModel.setTheme(mode) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
            item {
                SettingSection("阅读") {
                    Text("正文字号", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0.9f to "小", 1f to "标准", 1.15f to "大", 1.3f to "特大").forEach { (value, label) ->
                            FilterChip(
                                selected = kotlin.math.abs(readingTextScale - value) < 0.01f,
                                onClick = { viewModel.setReadingTextScale(value) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("行距", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0.9f to "紧凑", 1f to "标准", 1.18f to "宽松").forEach { (value, label) ->
                            FilterChip(
                                selected = kotlin.math.abs(readingLineSpacing - value) < 0.01f,
                                onClick = { viewModel.setReadingLineSpacing(value) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(showSignatures, role = Role.Switch,
                                onValueChange = { viewModel.setShowSignatures(it) }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("显示用户签名", style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = showSignatures, onCheckedChange = null)
                    }
                    Text("阅读工具条", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = readingDockMode == ReadingDockMode.AUTO,
                            onClick = { viewModel.setReadingDockMode(ReadingDockMode.AUTO) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text("自动显示") }
                        )
                        FilterChip(
                            selected = readingDockMode == ReadingDockMode.BOOKS,
                            onClick = { viewModel.setReadingDockMode(ReadingDockMode.BOOKS) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text("纯净阅读") }
                        )
                    }
                    Text(
                        "纯净阅读时，轻触正文两侧空白可短暂唤出工具条；顶部更多菜单始终可用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                SettingSection("账号", "${accounts.size} 个已保存账号") {
                    if (accounts.size <= 1) {
                        Text(
                            "再次登录其他账号后，可在这里快速切换。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    accounts.forEach { account ->
                        val active = account.uid == activeUid
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                .selectable(active, enabled = !accountBusy, role = Role.RadioButton) {
                                    if (!active) viewModel.switchAccount(account.uid)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = account.uid == activeUid,
                                onClick = null
                            )
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(account.username.ifBlank { "NGA 用户" }, style = MaterialTheme.typography.bodyLarge)
                                Text("UID ${account.uid}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { removeUid = account.uid }, enabled = !accountBusy) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription =
                                    "移除账号 " + account.username.ifBlank { account.uid })
                            }
                        }
                    }
                    TextButton(
                        onClick = { nav.navigate(Routes.ADD_ACCOUNT) },
                        enabled = !accountBusy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("添加账号") }
                }
            }
            item {
                SettingSection("访问域名", NgaDomains.options.firstOrNull { it.host == ngaDomain }?.label ?: ngaDomain) {
                    NgaDomains.options.forEach { option ->
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                .selectable(ngaDomain == option.host, enabled = !accountBusy, role = Role.RadioButton) {
                                    if (ngaDomain != option.host) viewModel.setNgaDomain(option.host)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = ngaDomain == option.host,
                                onClick = null
                            )
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    option.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        "切换后，新请求、登录页和网页版帖子会统一使用该域名。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                SettingSection("屏蔽用户", "${blockedUsers.size} 位用户") {
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("输入用户名") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (userInput.isNotBlank()) {
                                viewModel.addBlacklistUser(userInput.trim())
                                userInput = ""
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            if (userInput.isNotBlank()) {
                                viewModel.addBlacklistUser(userInput.trim())
                                userInput = ""
                            }
                        },
                        enabled = userInput.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("添加屏蔽用户") }
                    if (blockedUsers.isEmpty()) Text(
                        "尚未屏蔽用户", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    blockedUsers.forEach { value ->
                        RemovableSetting(value) { viewModel.removeBlacklistUser(value) }
                    }
                }
            }
            item {
                SettingSection("屏蔽标题关键词", "${blockedKeywords.size} 个关键词") {
                    OutlinedTextField(
                        value = keywordInput,
                        onValueChange = { keywordInput = it },
                        label = { Text("输入关键词") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (keywordInput.isNotBlank()) {
                                viewModel.addBlacklistKeyword(keywordInput.trim())
                                keywordInput = ""
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            if (keywordInput.isNotBlank()) {
                                viewModel.addBlacklistKeyword(keywordInput.trim())
                                keywordInput = ""
                            }
                        },
                        enabled = keywordInput.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("添加关键词") }
                    if (blockedKeywords.isEmpty()) Text(
                        "尚未屏蔽标题关键词", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    blockedKeywords.forEach { value ->
                        RemovableSetting(value) { viewModel.removeBlacklistKeyword(value) }
                    }
                }
            }
            item {
                SettingSection("存储", "离线缓存") {
                    CacheControls(activeUid, viewModel)
                }
            }
            if (activeUid.isNotBlank()) item {
                TextButton(
                    onClick = { confirmLogout = true },
                    enabled = !accountBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)
                ) {
                    Text("退出登录", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        }
    }

    accountIssue?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissAccountIssue,
            title = { Text("请核对账号设置") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = viewModel::dismissAccountIssue) { Text("知道了") } }
        )
    }
    accounts.firstOrNull { it.uid == removeUid }?.let { account ->
        val next = accounts.firstOrNull { it.uid != account.uid }
        val effect = when {
            account.uid != activeUid -> "当前登录账号保持不变。"
            next == null -> "移除后将退出登录。"
            else -> "移除后将切换到 ${next.username.ifBlank { next.uid }}。"
        }
        AlertDialog(
            onDismissRequest = { removeUid = null },
            shape = RoundedCornerShape(12.dp),
            title = { Text("从本机移除账号？") },
            text = {
                Text("${account.username.ifBlank { "NGA 用户" }}（UID ${account.uid}）的登录凭证将被清除。" +
                    effect + "本机收藏、草稿和阅读记录会保留。")
            },
            confirmButton = {
                TextButton(onClick = {
                    removeUid = null
                    viewModel.removeAccount(account.uid)
                }) { Text("移除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removeUid = null }) { Text("取消") } }
        )
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("退出登录？") },
            text = { Text("将清除当前账号的登录凭证。其他已保存账号、本机收藏、草稿和阅读记录会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    viewModel.logout()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("退出", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
private fun CacheControls(uid: String, model: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var usage by remember(uid) { mutableStateOf(emptyMap<String, Long>()) }
    var confirm by remember(uid) { mutableStateOf<String?>(null) }
    var busy by remember(uid) { mutableStateOf(false) }
    var message by remember(uid) { mutableStateOf("") }
    suspend fun refresh() {
        usage = withContext(Dispatchers.IO) {
            model.cacheUsage(uid) + ("图片" to (context.imageLoader.diskCache?.size ?: 0L))
        }
    }
    LaunchedEffect(uid) {
        try { refresh() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { message = "无法读取缓存用量" }
    }
    Text("正文与提醒保留至手动清理。列表与搜索会定期清理超过 14 天的记录。")
    if (usage.isEmpty() && message.isEmpty()) Text("正在统计缓存用量…")
    usage["响应数据"]?.let { Text("当前账号响应数据 · " + Formatter.formatFileSize(context, it)) }
    for (kind in listOf("主题正文", "浏览历史", "消息提醒", "列表与搜索", "图片")) {
        val value = usage[kind]
        val detail = when {
            value == null -> ""
            kind == "图片" -> "（所有账号） · " + Formatter.formatFileSize(context, value)
            else -> " · ${value} 项"
        }
        TextButton(enabled = !busy && (kind == "图片" || value != 0L) &&
            (value != null || message.isNotBlank()), onClick = { confirm = kind }) { Text("清理" + kind + detail) }
    }
    if (message.isNotBlank()) Text(message)
    confirm?.let { kind ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("清理${kind}？") },
            text = { Text(when (kind) {
                "图片" -> "将清空所有账号共用的图片缓存。"
                "浏览历史" -> "将删除当前账号的全部阅读位置和已读标记，无法撤销。"
                "主题正文" -> "将删除当前账号的离线正文。联网后可以重新加载，阅读位置会保留。"
                else -> "将移除当前账号的${kind}记录。"
            }) },
            confirmButton = { TextButton(onClick = {
                confirm = null
                busy = true
                scope.launch {
                    try {
                        if (kind == "图片") {
                            context.imageLoader.memoryCache?.clear()
                            withContext(Dispatchers.IO) { context.imageLoader.diskCache?.clear() }
                        } else model.clearGroup(uid, kind)
                        message = try {
                            refresh()
                            "已清理" + kind
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            usage = emptyMap()
                            "已清理$kind，用量暂时无法更新"
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { message = "清理失败，请重试" }
                    finally { busy = false }
                }
            }) { Text("清理") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("取消") } })
    }
}

// The account section follows appearance and reading in the settings list.
private const val ACCOUNT_SECTION_INDEX = 2

@Composable
private fun SettingSection(title: String, summary: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RemovableSetting(value: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "移除 $value")
        }
    }
}
