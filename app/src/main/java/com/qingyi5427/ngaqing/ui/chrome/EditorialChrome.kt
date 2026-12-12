package com.qingyi5427.ngaqing.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.adaptive.LocalV8LayoutPolicy

/** The dot is a visual accent. Only the actual title is announced as a heading. */
@Composable
internal fun EditorialPageTitle(title: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val comfortable = LocalV8LayoutPolicy.current.mediumComfortTypography
    val size = when {
        compact -> 28.sp
        comfortable -> 40.sp
        else -> 34.sp
    }
    val line = when {
        compact -> 34.sp
        comfortable -> 48.sp
        else -> 42.sp
    }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = size, lineHeight = line, modifier = Modifier.semantics { heading() },
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        Text(".", fontSize = size, lineHeight = line, modifier = Modifier.clearAndSetSemantics {},
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
}

/** The lightweight root masthead from the V8 HTML. It shares the real root navigation. */
@Composable
fun EditorialRootTopBar(
    nav: NavHostController,
    currentRoute: String,
    section: String,
    modifier: Modifier = Modifier
) {
    val policy = LocalV8LayoutPolicy.current
    val wide = policy.availableWidthDp >= 840f && !policy.compactHeight
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = if (wide) 60.dp else 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("NGA Qing", fontSize = if (wide) 13.sp else 12.sp,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val showDate = currentRoute == Routes.DISCOVER &&
            (policy.availableWidthDp - 88f) / LocalDensity.current.fontScale >= 198f
        if (wide || showDate) {
            Text("  /  $section", fontSize = 12.sp, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else Spacer(Modifier.weight(1f))
        if (wide) {
            Surface(shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.selectableGroup().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    rootTabs.forEach { (route, label) ->
                        val selected = route == currentRoute
                        Box(Modifier.heightIn(min = 48.dp)
                            .selectable(selected = selected, role = Role.Tab,
                                onClick = { if (!selected) nav.openRootTab(route) }),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.background(if (selected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent, RoundedCornerShape(10.dp))
                                .heightIn(min = 38.dp).padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center) {
                                Text(label, fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(16.dp))
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { menuOpen = true },
            contentAlignment = Alignment.Center) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Menu, contentDescription = "打开导航和更多选项",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp))
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                listOf(
                    Routes.DISCOVER to "发现", Routes.BOARDS to "版块",
                    Routes.FAVORITES to "收藏", Routes.PROFILE to "我的",
                    Routes.HISTORY to "阅读记录", Routes.SETTINGS to "设置"
                ).forEach { (route, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        menuOpen = false
                        if (route in listOf(Routes.DISCOVER, Routes.BOARDS,
                                Routes.FAVORITES, Routes.PROFILE)) nav.openRootTab(route)
                        else nav.navigate(route)
                    })
                }
            }
        }
    }
}
