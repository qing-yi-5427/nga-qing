package com.qingyi5427.ngaqing.ui.history

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.qingyi5427.ngaqing.data.local.FavoriteEntity
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.ReadingDockMode
import com.qingyi5427.ngaqing.data.local.SavedAccount
import com.qingyi5427.ngaqing.ui.RootPane
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.adaptive.calculatePaneLayout
import com.qingyi5427.ngaqing.ui.favorites.FavoritesScreen
import com.qingyi5427.ngaqing.ui.favorites.FavoritesViewModel
import com.qingyi5427.ngaqing.ui.post.FavoriteFolderUiState
import com.qingyi5427.ngaqing.ui.settings.SettingsScreen
import com.qingyi5427.ngaqing.ui.settings.SettingsViewModel
import com.qingyi5427.ngaqing.ui.theme.NgaQingTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w320dp-h568dp")
class LibraryInteractionRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun render(fontScale: Float = 1f, screen: @Composable (NavHostController) -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                NgaQingTheme {
                    Surface(Modifier.fillMaxSize()) {
                        screen(rememberNavController())
                    }
                }
            }
        }
    }

    @Test fun largeFontCardReservesRealSpaceForTheTitleAndControls() {
        val vm = mockk<FavoritesViewModel>(relaxed = true)
        every { vm.favorites } returns MutableStateFlow(listOf(
            FavoriteEntity("1", "收藏主题", "10", "作者", folder = "很长的分组名")
        ))
        every { vm.visitedTids } returns MutableStateFlow(emptySet())
        every { vm.folders } returns MutableStateFlow<List<String>>(emptyList())
        every { vm.syncing } returns MutableStateFlow(false)
        every { vm.syncMessage } returns MutableStateFlow<String?>(null)
        every { vm.syncError } returns MutableStateFlow<String?>(null)
        every { vm.actionError } returns MutableStateFlow<String?>(null)
        every { vm.manageFavorite } returns MutableStateFlow<FavoriteEntity?>(null)
        every { vm.manageState } returns MutableStateFlow<FavoriteFolderUiState>(FavoriteFolderUiState.Closed)
        every { vm.actionBusy } returns MutableStateFlow(false)
        render(2f) { nav ->
            RootPane(calculatePaneLayout(320f, 568f, null, 2f), nav, Routes.FAVORITES) {
                FavoritesScreen(nav, vm)
            }
        }
        val title = compose.onNodeWithText("收藏主题", useUnmergedTree = true)
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Title has no readable line at double font", title.bottom - title.top >= 30.dp)
        val menu = compose.onNodeWithContentDescription("搜索、排序与同步收藏")
            .assertIsDisplayed()
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
            .getUnclippedBoundsInRoot()
        assertTrue("Menu overflows the 320 dp window: $menu", menu.left >= 0.dp && menu.right <= 320.dp)
        val search = compose.onNodeWithContentDescription("搜索收藏")
            .assertIsDisplayed()
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
        val searchBounds = search.getUnclippedBoundsInRoot()
        val filterBounds = compose.onNodeWithText("已读").getUnclippedBoundsInRoot()
        assertTrue(filterBounds.right <= searchBounds.left && searchBounds.right <= menu.left)
        search.performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().performImeAction()
        compose.onNodeWithText("未读").performClick().assertIsSelected()
        compose.onNodeWithText("已读").performClick()
        compose.onNodeWithText("没有匹配的收藏").assertIsDisplayed()
    }

    @Test fun historyFallsBackToAReadableTitleAndKeepsTheResumeFloorFirst() {
        val vm = mockk<HistoryViewModel>(relaxed = true)
        every { vm.history } returns MutableStateFlow(listOf(
            HistoryEntity("1", " ", "特别长的作者名称".repeat(8), "10", lastFloor = 27)
        ))
        render(2f) { HistoryScreen(it, vm) }
        compose.onNodeWithText("（无标题）").assertIsDisplayed()
        compose.onNodeWithText("读到 27 楼 · ", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("删除浏览记录 （无标题）")
            .assertTouchHeightIsEqualTo(48.dp).performClick()
        compose.onNodeWithText("删除这条浏览记录？").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        verify(exactly = 0) { vm.remove(any()) }
    }

    @Test fun historySearchOpensFocusedAndSingleDeletionRequiresAnExplicitChoice() {
        val vm = mockk<HistoryViewModel>(relaxed = true)
        every { vm.history } returns MutableStateFlow(listOf(HistoryEntity("1", "主题", "作者", "10")))
        render { HistoryScreen(it, vm) }
        compose.onNodeWithContentDescription("搜索浏览历史").performClick()
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        field.performTextInput("作者")
        field.performImeAction()
        compose.onNodeWithText("清除搜索：作者").assertIsDisplayed()
        compose.onNodeWithContentDescription("清空历史").assertDoesNotExist()
        compose.onNodeWithContentDescription("删除浏览记录 主题").performClick()
        compose.onNodeWithText("删除这条浏览记录？").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        verify(exactly = 0) { vm.remove(any()) }
        compose.onNodeWithContentDescription("删除浏览记录 主题").performClick()
        compose.onNodeWithText("删除").performClick()
        verify(exactly = 1) { vm.remove("1") }
    }

    @Test fun currentAccountTapIsInertAndRemovingItRequiresConfirmation() {
        val issue = MutableStateFlow<String?>(null)
        val vm = mockk<SettingsViewModel>(relaxed = true) {
            every { accountBusy } returns MutableStateFlow(false)
            every { accountIssue } returns issue
            every { themeMode } returns MutableStateFlow("light")
            every { ngaDomain } returns MutableStateFlow(NgaDomains.DEFAULT_HOST)
            every { blacklistUsers } returns MutableStateFlow<Set<String>>(emptySet())
            every { blacklistKeywords } returns MutableStateFlow<Set<String>>(emptySet())
            every { readingTextScale } returns MutableStateFlow(1f)
            every { readingLineSpacing } returns MutableStateFlow(1f)
            every { readingDockMode } returns MutableStateFlow(ReadingDockMode.AUTO)
            every { showSignatures } returns MutableStateFlow(true)
            every { accounts } returns MutableStateFlow(listOf(
                SavedAccount("1", "cid-a", "账号甲"), SavedAccount("2", "cid-b", "账号乙")
            ))
            every { activeUid } returns MutableStateFlow("1")
        }
        render { SettingsScreen(it, vm) }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        compose.onNodeWithText("显示用户签名").performScrollTo().assertIsOn().performClick()
        verify(exactly = 1) { vm.setShowSignatures(false) }
        compose.onNodeWithText("账号管理").assertIsDisplayed().performClick()
        compose.onNodeWithText("账号甲").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        compose.onNodeWithText("账号甲").performClick()
        verify(exactly = 0) { vm.switchAccount(any()) }
        compose.onNodeWithContentDescription("移除账号 账号甲").performClick()
        compose.onNodeWithText("将切换到 账号乙", substring = true).assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        verify(exactly = 0) { vm.removeAccount(any()) }
        compose.onNodeWithContentDescription("移除账号 账号甲").performClick()
        compose.onNodeWithText("移除").performClick()
        verify(exactly = 1) { vm.removeAccount("1") }
        compose.runOnIdle { issue.value = "请确认登录状态" }
        compose.onNodeWithText("请确认登录状态").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
        verify(exactly = 1) { vm.dismissAccountIssue() }
        verify(exactly = 1) { vm.removeAccount("1") }
    }
}
