package com.qingyi5427.ngaqing.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.chrome.AppTopBar

@Composable
internal fun DraftsScreen(nav: NavHostController, drafts: List<DraftEntity>) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        AppTopBar("草稿", navigationIcon = {
            IconButton(onClick = { nav.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        })
        if (drafts.isEmpty()) {
            Text("暂无草稿", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(drafts, key = DraftEntity::key) { draft ->
                    val destination = when {
                        draft.kind == "new" -> "发布主题"
                        draft.targetPid.isBlank() -> "回复主题 · ${draft.tid}"
                        draft.kind == "quote" -> "引用 #${draft.targetFloor} · ${draft.tid}"
                        else -> "回复 #${draft.targetFloor} · ${draft.tid}"
                    }
                    Column(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.draftRoute(draft)) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(destination, style = MaterialTheme.typography.labelLarge)
                        Text(draft.subject.ifBlank { draft.content }, modifier = Modifier.padding(top = 4.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
