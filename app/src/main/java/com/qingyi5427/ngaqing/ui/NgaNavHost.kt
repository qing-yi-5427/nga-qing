package com.qingyi5427.ngaqing.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.rememberDrawerState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qingyi5427.ngaqing.ui.board.BoardScreen
import com.qingyi5427.ngaqing.ui.board.boardIdentityKey
import com.qingyi5427.ngaqing.ui.adaptive.PaneLayout
import com.qingyi5427.ngaqing.ui.adaptive.FoldBounds
import com.qingyi5427.ngaqing.ui.adaptive.FoldGeometry
import com.qingyi5427.ngaqing.ui.adaptive.calculatePaneLayout
import com.qingyi5427.ngaqing.ui.adaptive.decideV8LayoutPolicy
import com.qingyi5427.ngaqing.ui.adaptive.LocalV8LayoutPolicy
import com.qingyi5427.ngaqing.ui.discover.DiscoverScreen
import com.qingyi5427.ngaqing.ui.login.LoginScreen
import com.qingyi5427.ngaqing.ui.favorites.FavoritesScreen
import com.qingyi5427.ngaqing.ui.post.PostScreen
import com.qingyi5427.ngaqing.ui.profile.ProfileScreen
import com.qingyi5427.ngaqing.ui.profile.DraftsScreen
import com.qingyi5427.ngaqing.ui.root.RootViewModel
import com.qingyi5427.ngaqing.ui.search.SearchScreen
import com.qingyi5427.ngaqing.ui.settings.SettingsScreen
import com.qingyi5427.ngaqing.ui.history.HistoryScreen
import com.qingyi5427.ngaqing.ui.thread.ThreadListScreen
import com.qingyi5427.ngaqing.ui.thread.ThreadListViewModel
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.ui.compose.NewTopicScreen
import com.qingyi5427.ngaqing.ui.community.CommunityScreen
import com.qingyi5427.ngaqing.ui.user.UserScreen
import com.qingyi5427.ngaqing.ui.web.WebEditorScreen
import com.qingyi5427.ngaqing.ui.theme.NgaQingTheme
import com.qingyi5427.ngaqing.ui.chrome.AppNavigationRail
import com.qingyi5427.ngaqing.ui.chrome.LocalRootNavigationRail
import com.qingyi5427.ngaqing.ui.chrome.openRootTab
import com.qingyi5427.ngaqing.ui.chrome.RootNavigationRailWidth
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.min

// Compose tweens honor the platform MotionDurationScale; reduced motion (scale 0) snaps.
private const val CHILD_TRANSITION_MILLIS = NgaMotion.NavigationMillis
private const val TAB_TRANSITION_MILLIS = NgaMotion.StateMillis

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pageEnter(
    expanded: Boolean,
    hasHinge: Boolean,
    shortDistancePx: Int,
    popping: Boolean
): EnterTransition {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return when (navigationMotionKind(from, to, expanded, hasHinge)) {
        NavigationMotionKind.NONE -> EnterTransition.None
        NavigationMotionKind.ROOT_TAB -> fadeIn(
            animationSpec = tween(TAB_TRANSITION_MILLIS), initialAlpha = 0f)
        NavigationMotionKind.CHILD -> {
            if (popping) return EnterTransition.None
            val direction = navigationDirection(from, to, popping)
            slideInHorizontally(
                initialOffsetX = { width -> childEnterOffset(width, shortDistancePx, direction) },
                animationSpec = tween(CHILD_TRANSITION_MILLIS, easing = FastOutSlowInEasing)
            ) + fadeIn(initialAlpha = 0f, animationSpec = tween(150))
        }
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pageExit(
    expanded: Boolean,
    hasHinge: Boolean,
    shortDistancePx: Int,
    popping: Boolean
): ExitTransition {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return when (navigationMotionKind(from, to, expanded, hasHinge)) {
        NavigationMotionKind.NONE -> ExitTransition.None
        NavigationMotionKind.ROOT_TAB -> fadeOut(animationSpec = tween(TAB_TRANSITION_MILLIS))
        NavigationMotionKind.CHILD -> if (popping) {
            slideOutHorizontally(
                targetOffsetX = { width -> childEnterOffset(width, shortDistancePx, 1) },
                animationSpec = tween(CHILD_TRANSITION_MILLIS, easing = FastOutSlowInEasing)
            ) + fadeOut(targetAlpha = 0f, animationSpec = tween(150))
        } else ExitTransition.None
    }
}

@Composable
fun NgaNavHost(
    modifier: Modifier = Modifier,
    root: RootViewModel = hiltViewModel()
) {
    val home by root.home.collectAsStateWithLifecycle()
    val snapshot = home
    val authSession = snapshot?.session
    val themeMode = snapshot?.theme ?: "system"
    if (authSession == null) {
        // Do not construct a throwaway navigation graph or window listener for the
        // transient state before DataStore supplies the first account snapshot.
        NgaQingTheme(themeMode = themeMode) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        return
    }
    val activity = LocalContext.current as Activity
    val windowLayoutFlow = remember(activity) {
        flow {
            // The backend probes vendor extension classes on first use. Keep
            // registration and delivery on Main, but resolve it off the UI thread.
            val tracker = withContext(Dispatchers.Default) { WindowInfoTracker.getOrCreate(activity) }
            emitAll(tracker.windowLayoutInfo(activity))
        }
    }
    val windowFeatures by remember(windowLayoutFlow) {
        windowLayoutFlow.map { it.displayFeatures }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val readerIsDark by rememberUpdatedState(dark)

    var previousNav by remember { mutableStateOf<NavHostController?>(null) }
    // Revision changes on login, logout and every account switch, including A → B → A.
    // Keying the tree replaces the controller; clear old entries so their ViewModelStores close.
    key(authSession.uid, authSession.cid, authSession.revision) {
    val nav = rememberNavController()
    var readerFocusMode by rememberSaveable { mutableStateOf(false) }
    var readerPaneWidth by rememberSaveable { mutableFloatStateOf(300f) }
    LaunchedEffect(nav) {
        previousNav?.takeIf { it !== nav }?.let { old ->
            runCatching { old.graph }.getOrNull()?.let { graph ->
                old.popBackStack(graph.id, inclusive = true)
            }
        }
        previousNav = nav
    }
    LaunchedEffect(activity, dark) {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    NgaQingTheme(
        themeMode = themeMode,
        readingTextScale = snapshot.textScale,
        readingLineSpacing = snapshot.lineSpacing,
        showSignatures = snapshot.showSignatures
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            var windowOrigin by remember { mutableStateOf(Offset.Zero) }
            val density = LocalDensity.current
            BoxWithConstraints(
                Modifier.fillMaxSize().onGloballyPositioned {
                    windowOrigin = it.positionInWindow()
                }
            ) {
                val windowWidth = maxWidth.value
                val windowHeight = maxHeight.value
                val safeTop = with(density) { WindowInsets.safeDrawing.getTop(density).toDp().value }
                val safeBottom = with(density) { WindowInsets.safeDrawing.getBottom(density).toDp().value }
                val safeLeft = with(density) { WindowInsets.safeDrawing.getLeft(density,
                    LocalLayoutDirection.current).toDp().value }
                val safeRight = with(density) { WindowInsets.safeDrawing.getRight(density,
                    LocalLayoutDirection.current).toDp().value }
                val contentHeight = (windowHeight - safeTop - safeBottom).coerceAtLeast(0f)
                val contentWidth = (windowWidth - safeLeft - safeRight).coerceAtLeast(0f)
                val fold = windowFeatures.filterIsInstance<FoldingFeature>()
                    .firstOrNull {
                        it.isSeparating || it.occlusionType == FoldingFeature.OcclusionType.FULL
                    }
                    ?.let { feature ->
                        with(density) {
                            FoldGeometry(
                                bounds = FoldBounds(
                                    (feature.bounds.left - windowOrigin.x).toDp().value,
                                    (feature.bounds.top - windowOrigin.y).toDp().value,
                                    (feature.bounds.right - windowOrigin.x).toDp().value,
                                    (feature.bounds.bottom - windowOrigin.y).toDp().value
                                ),
                                vertical = feature.orientation == FoldingFeature.Orientation.VERTICAL,
                                separating = true
                            )
                        }
                    }
                // Destination lambdas observe the active geometry without rebuilding the graph.
                val panes by rememberUpdatedState(calculatePaneLayout(windowWidth, windowHeight, fold,
                    fontScale = density.fontScale, preferredListWidth = readerPaneWidth,
                    contentHeight = contentHeight, contentWidth = contentWidth))
                val policy = decideV8LayoutPolicy(windowWidth, windowHeight,
                    density.fontScale, fold, contentHeight, contentWidth)
                val shortDistancePx = with(density) { 32.dp.roundToPx() }
                val hasHinge = fold != null
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.width(panes.viewportWidth.dp)
                            .offset(x = panes.viewportLeft.dp)
                            .offset(y = panes.viewportTop.dp)
                            .height(panes.viewportHeight.dp)
                            .clipToBounds()
                    ) {
                        CompositionLocalProvider(LocalV8LayoutPolicy provides policy) {
                        NavHost(
                            navController = nav,
                            startDestination = Routes.DISCOVER,
                            modifier = modifier.fillMaxSize(),
                            enterTransition = { pageEnter(panes.isTwoPane, hasHinge, shortDistancePx, popping = false) },
                            exitTransition = { pageExit(panes.isTwoPane, hasHinge, shortDistancePx, popping = false) },
                            popEnterTransition = { pageEnter(panes.isTwoPane, hasHinge, shortDistancePx, popping = true) },
                            popExitTransition = { pageExit(panes.isTwoPane, hasHinge, shortDistancePx, popping = true) }
                        ) {
                        composable(Routes.LOGIN) { SinglePane(panes) { LoginScreen(nav) } }
                        composable(Routes.ADD_ACCOUNT) { SinglePane(panes) { LoginScreen(nav, addingAccount = true) } }

                        composable(Routes.DISCOVER) {
                            RootPane(panes, nav, Routes.DISCOVER) {
                                DiscoverScreen(nav, guest = authSession.uid.isBlank())
                            }
                        }

                        composable(Routes.BOARDS) {
                            RootPane(panes, nav, Routes.BOARDS) { BoardScreen(nav) }
                        }

                        composable(
                            route = Routes.THREADS,
                            arguments = listOf(
                                navArgument("fid") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType },
                                navArgument("stid") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStack ->
                            val boardEntry = remember(backStack) {
                                nav.previousBackStackEntry?.takeIf { it.destination.route == Routes.BOARDS }
                            }
                            val contentPanes = panes
                            val showDual = contentPanes.isTwoPane
                            val openBoard: (com.qingyi5427.ngaqing.data.model.Board) -> Unit = { board ->
                                if (showDual) {
                                    nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid)) {
                                        popUpTo(Routes.THREADS) { inclusive = true }
                                    }
                                } else {
                                    nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid))
                                }
                            }
                            val drawerState = rememberDrawerState(DrawerValue.Closed)
                            val drawerScope = rememberCoroutineScope()
                            ModalNavigationDrawer(
                                drawerState = drawerState,
                                gesturesEnabled = drawerState.isOpen,
                                drawerContent = {
                                    ModalDrawerSheet(Modifier.widthIn(max = 340.dp)
                                        .fillMaxWidth().fillMaxHeight()) {
                                        Row(Modifier.fillMaxWidth().padding(8.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly) {
                                            listOf(
                                                Routes.DISCOVER to "发现", Routes.BOARDS to "版块",
                                                Routes.FAVORITES to "收藏", Routes.PROFILE to "我的"
                                            ).forEach { (route, label) ->
                                                TextButton(onClick = {
                                                    drawerScope.launch { drawerState.close() }
                                                    nav.openRootTab(route)
                                                }, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                                            }
                                        }
                                        if (drawerState.isOpen) {
                                            BoardScreen(nav,
                                                viewModel = hiltViewModel(boardEntry ?: backStack),
                                                showBottomBar = false,
                                                onOpenBoard = { board ->
                                                    drawerScope.launch { drawerState.close() }
                                                    openBoard(board)
                                                })
                                        }
                                    }
                                }
                            ) {
                            val threadListVm: ThreadListViewModel = hiltViewModel(backStack)
                            ReadingPane(contentPanes, nav, Routes.THREADS) { readingPanes ->
                                ThreadRouteContent(readingPanes, nav, root, threadListVm,
                                    onOpenBoard = openBoard,
                                    onShowBoards = { drawerScope.launch { drawerState.open() } })
                            }
                            }
                        }

                        composable(
                            route = Routes.POSTS,
                            arguments = listOf(
                                navArgument("tid") { type = NavType.StringType },
                                navArgument("pid") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("notificationPage") { type = NavType.IntType; defaultValue = 0 },
                                navArgument("draftKind") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("draftPid") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("fid") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("stid") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { backStack ->
                            val tid = backStack.arguments?.getString("tid") ?: ""
                            val directSource = remember(backStack) {
                                val args = backStack.arguments
                                args?.getString("fid")?.let {
                                    Board(it, args.getString("name").orEmpty(), stid = args.getString("stid"))
                                }
                            }
                            val threadEntry = remember(backStack) {
                                if (directSource != null) backStack else
                                    nav.previousBackStackEntry?.takeIf { it.destination.route == Routes.THREADS }
                            }
                            val contentPanes = panes
                            val postLayout = resolvePostRouteLayout(contentPanes,
                                hasThreadSource = threadEntry != null, focusMode = readerFocusMode)
                            val canFocus = postLayout.canFocus
                            val showDual = postLayout.showDual
                            val drawerState = rememberDrawerState(DrawerValue.Closed)
                            val drawerScope = rememberCoroutineScope()
                            ModalNavigationDrawer(
                                drawerState = drawerState,
                                gesturesEnabled = drawerState.isOpen,
                                drawerContent = {
                                    ModalDrawerSheet(Modifier.widthIn(max = 340.dp)
                                        .fillMaxWidth().fillMaxHeight()) {
                                        Row(Modifier.fillMaxWidth().padding(8.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly) {
                                            listOf(
                                                Routes.DISCOVER to "发现", Routes.BOARDS to "版块",
                                                Routes.FAVORITES to "收藏", Routes.PROFILE to "我的"
                                            ).forEach { (route, label) ->
                                                TextButton(onClick = {
                                                    drawerScope.launch { drawerState.close() }
                                                    nav.openRootTab(route)
                                                }, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                                            }
                                        }
                                        if (drawerState.isOpen) {
                                            BoardScreen(nav, viewModel = hiltViewModel(backStack),
                                                showBottomBar = false,
                                                onOpenBoard = { board ->
                                                    drawerScope.launch { drawerState.close() }
                                                    nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid))
                                                })
                                        }
                                    }
                                }
                            ) {
                            ReadingPane(contentPanes, nav, Routes.POSTS) { readingPanes ->
                                PostRouteContent(readingPanes, postLayout,
                                    readerPaneWidth = readerPaneWidth,
                                    onReaderPaneWidthChange = { readerPaneWidth = it },
                                    threadList = {
                                        threadEntry?.let { sourceEntry ->
                                            ThreadListScreen(
                                                nav = nav,
                                                viewModel = hiltViewModel(sourceEntry),
                                                root = root,
                                                selectedTid = tid,
                                                onOpenPost = { selected ->
                                                    if (selected != tid) {
                                                        nav.navigate(Routes.discussionRoute(selected, directSource)) {
                                                            popUpTo(Routes.POSTS) { inclusive = true }
                                                        }
                                                    }
                                                },
                                                onOpenBoard = { board ->
                                                    nav.navigate(Routes.threadRoute(board.fid, board.name, board.stid)) {
                                                        popUpTo(if (directSource != null) Routes.POSTS else Routes.THREADS) {
                                                            inclusive = true
                                                        }
                                                    }
                                                },
                                                onShowBoards = { drawerScope.launch { drawerState.open() } }
                                            )
                                        }
                                    },
                                    post = {
                                        PostScreen(nav, dark = readerIsDark, root = root,
                                            isFocusMode = canFocus && readerFocusMode,
                                            onToggleFocus = if (canFocus) ({ readerFocusMode = !readerFocusMode }) else null,
                                            onShowBoards = { drawerScope.launch { drawerState.open() } },
                                            boardName = threadEntry?.arguments?.getString("name"))
                                    })
                            }
                            }
                        }

                        composable(Routes.FAVORITES) {
                            RootPane(panes, nav, Routes.FAVORITES) { FavoritesScreen(nav) }
                        }

                        composable(Routes.PROFILE) {
                            val uid = authSession.uid
                            val hasDrafts by remember(uid) { root.hasDrafts(uid) }.collectAsStateWithLifecycle(false)
                            RootPane(panes, nav, Routes.PROFILE) { ProfileScreen(nav, hasDrafts = hasDrafts) }
                        }

                        composable(Routes.DRAFTS) {
                            val uid = authSession.uid
                            val drafts by remember(uid) { root.drafts(uid) }.collectAsStateWithLifecycle(emptyList())
                            SinglePane(panes) { DraftsScreen(nav, drafts) }
                        }

                        composable(Routes.SETTINGS) { SinglePane(panes) { SettingsScreen(nav) } }

                        composable(Routes.HISTORY) { SinglePane(panes) { HistoryScreen(nav) } }

                        composable(
                            route = Routes.SEARCH,
                            arguments = listOf(
                                navArgument("fid") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("stid") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("name") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("query") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStack ->
                            val fid = backStack.arguments?.getString("fid")
                            val stid = backStack.arguments?.getString("stid")
                            val name = backStack.arguments?.getString("name")
                            val query = backStack.arguments?.getString("query")
                            SinglePane(panes) { SearchScreen(nav, fid, stid, scopeName = name, initialQuery = query) }
                        }

                        composable(
                            route = Routes.NEW_TOPIC,
                            arguments = listOf(
                                navArgument("fid") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType },
                                navArgument("stid") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) {
                            SinglePane(panes) { NewTopicScreen(nav) }
                        }

                        composable(Routes.COMMUNITY) { SinglePane(panes) { CommunityScreen(nav) } }

                        composable(
                            route = Routes.USER,
                            arguments = listOf(
                                navArgument("uid") { type = NavType.StringType },
                                navArgument("name") { type = NavType.StringType }
                            )
                        ) { SinglePane(panes) { UserScreen(nav) } }

                        composable(
                            route = Routes.WEB_EDITOR,
                            arguments = listOf(
                                navArgument("url") { type = NavType.StringType },
                                navArgument("title") { type = NavType.StringType }
                            )
                        ) { SinglePane(panes) { WebEditorScreen(nav) } }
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
private fun SinglePane(panes: PaneLayout, content: @Composable () -> Unit) {
    PaneContent(panes, safeSingle = true, content = content)
}

@Composable
private fun effectiveRootRailWidth(insets: WindowInsets = WindowInsets.safeDrawing): androidx.compose.ui.unit.Dp {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val startInset = with(density) { insets.getLeft(density, layoutDirection).toDp() }
    return RootNavigationRailWidth + startInset
}

/** The rail consumes real width; preserve two readable panes whenever both minimums still fit. */
internal fun railAdjustedPaneLayout(panes: PaneLayout, railWidth: Float): PaneLayout {
    if (!panes.isTwoPane || panes.gutterWidth > 1f) return panes
    val remaining = (panes.viewportWidth - railWidth).coerceAtLeast(0f)
    val minimumList = 280f
    val minimumDetail = 360f
    val gutter = 1f
    if (remaining < minimumList + minimumDetail + gutter) {
        return panes.copy(
            viewportLeft = 0f, viewportWidth = remaining,
            listWidth = 0f, gutterWidth = 0f, detailWidth = remaining,
            singlePaneLeft = 0f, singlePaneWidth = remaining
        )
    }
    val list = min(360f, (remaining * 0.38f).coerceAtLeast(minimumList))
    return panes.copy(
        viewportLeft = 0f, viewportWidth = remaining,
        listWidth = list, gutterWidth = gutter, detailWidth = remaining - list - gutter,
        singlePaneLeft = 0f, singlePaneWidth = remaining
    )
}

/** Reading routes retain the same controller and entries while adding the board tab rail. */
@Composable
internal fun ReadingPane(
    panes: PaneLayout,
    nav: NavHostController,
    route: String,
    railInsets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable (PaneLayout) -> Unit
) {
    // HTML V8 keeps exactly the content panes; navigation is available through
    // the root masthead and the reader's temporary board drawer.
    CompositionLocalProvider(LocalRootNavigationRail provides
        (route == Routes.THREADS && panes.isTwoPane)) { content(panes) }
}

internal data class PostRouteLayout(val canFocus: Boolean, val showDual: Boolean)

/** A direct post from favorites, history or a deep link has no list to restore. */
internal fun resolvePostRouteLayout(
    panes: PaneLayout,
    hasThreadSource: Boolean,
    focusMode: Boolean
): PostRouteLayout {
    val canFocus = panes.isTwoPane && hasThreadSource
    return PostRouteLayout(canFocus = canFocus, showDual = canFocus && !focusMode)
}

/** The production post composition, shared with full-window visual regression tests. */
@Composable
internal fun PostRouteContent(
    panes: PaneLayout,
    layout: PostRouteLayout,
    readerPaneWidth: Float,
    onReaderPaneWidthChange: (Float) -> Unit,
    threadList: @Composable () -> Unit,
    post: @Composable () -> Unit
) {
    val density = LocalDensity.current
    var dragWidth by remember { mutableFloatStateOf(0f) }
    val readerPanes = if (layout.canFocus && !layout.showDual && !panes.hasResizableDivider) {
        // A physical fold still occupies the gap in focus mode. Keep the article on its side.
        panes.copy(singlePaneLeft = panes.listWidth + panes.gutterWidth,
            singlePaneWidth = panes.detailWidth)
    } else panes
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (layout.showDual) {
                Box(Modifier.width(panes.listWidth.dp).fillMaxHeight()) { threadList() }
                Spacer(Modifier.width(panes.gutterWidth.dp).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                PaneContent(readerPanes, safeSingle = !layout.showDual, maxContentWidth = 720.dp) {
                    post()
                }
            }
        }
        if (layout.showDual && panes.hasResizableDivider) {
            val maxWidth = panes.maxListWidth
            val currentWidth = readerPaneWidth.coerceIn(250f, maxWidth)
            val dividerDrag = rememberDraggableState { delta ->
                dragWidth = (dragWidth + delta / density.density).coerceIn(250f, maxWidth)
                onReaderPaneWidthChange(dragWidth)
            }
            Box(Modifier.align(Alignment.CenterStart).offset(x = (panes.listWidth - 24f).dp)
                .width(48.dp).height(64.dp)
                .testTag("reader-pane-divider")
                .semantics {
                    contentDescription = "调整主题列表宽度"
                    customActions = listOf(
                        CustomAccessibilityAction("加宽主题列表") {
                            onReaderPaneWidthChange((currentWidth + 20f).coerceAtMost(maxWidth))
                            true
                        },
                        CustomAccessibilityAction("缩窄主题列表") {
                            onReaderPaneWidthChange((currentWidth - 20f).coerceAtLeast(250f))
                            true
                        }
                    )
                }
                .draggable(dividerDrag, Orientation.Horizontal,
                    onDragStarted = { dragWidth = currentWidth }),
                contentAlignment = Alignment.Center) {
                Box(Modifier.width(4.dp).height(48.dp)
                    .background(MaterialTheme.colorScheme.outline,
                        androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
            }
        }
    }
}

/** One thread-list VM stays on the back stack as the article's left pane. */
@Composable
internal fun ThreadRouteContent(
    panes: PaneLayout,
    nav: NavHostController,
    root: RootViewModel,
    viewModel: ThreadListViewModel,
    onOpenBoard: (Board) -> Unit,
    onShowBoards: () -> Unit
) {
    ThreadRoutePanes(panes, threadList = {
        ThreadListScreen(nav, viewModel = viewModel, root = root,
            onOpenBoard = onOpenBoard, onShowBoards = onShowBoards)
    })
}

/** Keep the same list mounted while changing its width and the adjacent reader placeholder. */
@Composable
internal fun ThreadRoutePanes(panes: PaneLayout, threadList: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.offset(x = (if (panes.isTwoPane) 0f else panes.singlePaneLeft).dp)
            .width((if (panes.isTwoPane) panes.listWidth else panes.singlePaneWidth).dp)
            .fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { threadList() }
        }
        if (panes.isTwoPane) {
            Spacer(Modifier.width(panes.gutterWidth.dp).fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant))
            Box(Modifier.weight(1f).fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .testTag("thread-empty-reader"), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("选择主题开始阅读", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("从左侧主题列表选择一篇帖子",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
internal fun RootPane(
    panes: PaneLayout,
    nav: NavHostController,
    route: String,
    railInsets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable () -> Unit
) {
    // Each root route owns one safe canvas; the masthead provides wide navigation.
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset(x = panes.singlePaneLeft.dp)
            .width(panes.singlePaneWidth.dp).fillMaxHeight()) {
            RootContentPolicy(content = content)
        }
    }
}

/** Root screens decide their own columns and type after rail/hinge space is allocated. */
@Composable
private fun RootContentPolicy(
    railConsumesStartInset: Boolean = false,
    content: @Composable () -> Unit
) {
    val parent = LocalV8LayoutPolicy.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val endInset = if (railConsumesStartInset) with(density) {
            WindowInsets.safeDrawing.getRight(density, direction).toDp().value
        } else 0f
        val inheritedWidth = parent.availableWidthDp.takeIf { it > 0f } ?: maxWidth.value
        val inheritedHeight = parent.availableHeightDp.takeIf { it > 0f } ?: maxHeight.value
        val contentWidth = minOf(inheritedWidth,
            (maxWidth.value - endInset).coerceAtLeast(0f))
        val contentHeight = minOf(inheritedHeight, maxHeight.value)
        val rootPolicy = decideV8LayoutPolicy(contentWidth, contentHeight, density.fontScale)
            .copy(readerTwoPane = parent.readerTwoPane)
        CompositionLocalProvider(
            LocalV8LayoutPolicy provides rootPolicy,
            LocalRootNavigationRail provides
                (rootPolicy.availableWidthDp >= 840f && !rootPolicy.compactHeight)
        ) { content() }
    }
}

@Composable
private fun PaneContent(
    panes: PaneLayout,
    safeSingle: Boolean,
    maxContentWidth: androidx.compose.ui.unit.Dp = 760.dp,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.offset(x = (if (safeSingle) panes.singlePaneLeft else 0f).dp)
                .width((if (safeSingle) panes.singlePaneWidth else panes.detailWidth).dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = maxContentWidth).fillMaxSize()) { content() }
        }
    }
}
