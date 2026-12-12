package com.qingyi5427.ngaqing.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.NgaMotion
import com.qingyi5427.ngaqing.ui.design.NgaGlassSurface

internal data class TabDef(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector
)

internal val rootTabs = listOf(
    TabDef(Routes.DISCOVER, "发现", Icons.Filled.Home, Icons.Outlined.Home),
    TabDef(Routes.BOARDS, "版块", Icons.Filled.ViewList, Icons.Outlined.ViewList),
    TabDef(Routes.FAVORITES, "收藏", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    TabDef(Routes.PROFILE, "我的", Icons.Filled.Person, Icons.Outlined.PersonOutline)
)

/** Includes the visible rail and its inset allowance inside the existing safe viewport. */
val RootNavigationRailWidth = 88.dp

/** Wide destinations provide this so their existing bottom dock calls become no-ops. */
val LocalRootNavigationRail = staticCompositionLocalOf { false }

/** Keep the last scrollable row clear of the floating dock and three-button navigation. */
@Composable
internal fun rootDockClearance() = 96.dp + with(LocalDensity.current) {
    WindowInsets.navigationBars.getBottom(this).toDp()
}

internal fun NavHostController.openRootTab(route: String) {
    if (currentDestination?.route == route) return
    // A root already on this stack keeps its ViewModel and scroll position.
    if (popBackStack(route, inclusive = false, saveState = true)) return
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    // Restoring a saved tab can also restore a child such as Threads. A tab
    // tap always lands on the tab's root while preserving that root's state.
    if (currentDestination?.route != route) popBackStack(route, inclusive = false)
}

private fun NavHostController.openBoardDirectory() {
    if (!popBackStack(Routes.BOARDS, inclusive = false)) {
        navigate(Routes.BOARDS) {
            popUpTo(graph.findStartDestination().id)
            launchSingleTop = true
        }
    }
}

/** Lightweight secondary title bar; existing screens keep their navigation and actions. */
@Composable
fun AppTopBar(
    title: String,
    onTitleClick: (() -> Unit)? = null,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(windowInsets)
            .background(MaterialTheme.colorScheme.surface)
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (navigationIcon != null) {
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                navigationIcon()
            }
        }
        Box(Modifier.weight(1f).heightIn(min = 48.dp)
            .then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier)
            .padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (actions != null) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
    }
}

/** Compact root navigation floats over the content; callers place it in a root Box overlay. */
@Composable
fun AppBottomBar(
    nav: NavHostController,
    currentRoute: String,
    visible: Boolean = true,
    selectedRoute: String = currentRoute
) {
    if (LocalRootNavigationRail.current) return
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = NgaMotion.overlayEnter,
            exit = NgaMotion.overlayExit
        ) {
            Surface(
                modifier = Modifier.testTag("root-bottom-dock"),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 4.dp
            ) {
                Row(
                    Modifier.selectableGroup().padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rootTabs.forEach { tab ->
                        val selected = selectedRoute == tab.route
                        val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        Column(
                            Modifier.width(64.dp).heightIn(min = 52.dp)
                                .testTag("root-tab-${tab.route}")
                                .clip(RoundedCornerShape(19.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .selectable(selected = selected, role = Role.Tab, onClick = {
                                    if (currentRoute != tab.route) nav.openRootTab(tab.route)
                                }),
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                if (selected) tab.selectedIcon else tab.icon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = tint
                            )
                            Text(
                                tab.label,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                color = tint
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The mark and root destinations form one vertically centered group below system bars. */
@Composable
fun AppNavigationRail(
    nav: NavHostController,
    currentRoute: String,
    selectedRoute: String = currentRoute,
    safeInsets: WindowInsets = WindowInsets.safeDrawing,
    railWidth: androidx.compose.ui.unit.Dp = RootNavigationRailWidth
) {
    BoxWithConstraints(
        Modifier.width(railWidth).fillMaxHeight()
            .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
        contentAlignment = Alignment.Center
    ) {
        NgaGlassSurface(
            modifier = Modifier.heightIn(max = (maxHeight - 16.dp).coerceAtLeast(0.dp))
                .testTag("root-navigation-group"),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 3.dp
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).selectableGroup().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(Modifier.width(56.dp).height(48.dp), contentAlignment = Alignment.Center) {
                    Text("N", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                }
                rootTabs.forEach { tab ->
                    val selected = selectedRoute == tab.route
                    Column(
                        Modifier.width(56.dp).heightIn(min = 60.dp)
                            .testTag("root-tab-${tab.route}")
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
                                else Color.Transparent,
                                RoundedCornerShape(18.dp)
                            )
                            .selectable(selected = selected, role = Role.Tab, onClick = {
                                if (currentRoute != tab.route) {
                                    if (tab.route == Routes.BOARDS && selectedRoute == Routes.BOARDS) {
                                        nav.openBoardDirectory()
                                    } else {
                                        nav.openRootTab(tab.route)
                                    }
                                }
                            }),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            tab.label,
                            fontSize = 11.sp,
                            maxLines = 1,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
