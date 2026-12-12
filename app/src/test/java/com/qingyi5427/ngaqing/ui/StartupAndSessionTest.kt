package com.qingyi5427.ngaqing.ui

import androidx.lifecycle.SavedStateHandle
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.ThreadPage
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import com.qingyi5427.ngaqing.ui.discover.DiscoverState
import com.qingyi5427.ngaqing.ui.discover.DiscoverViewModel
import com.qingyi5427.ngaqing.ui.login.LoginViewModel
import com.qingyi5427.ngaqing.ui.web.WebEditorViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupAndSessionTest {
    @Before fun setup() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun teardown() = Dispatchers.resetMain()

    @Test fun freshDiscussionsArriveBeforeSlowDirectoryAndAreNotRequestedTwice() = runTest {
        val directory = CompletableDeferred<List<BoardGroup>>()
        val board = Board("12", "数码")
        val groups = listOf(BoardGroup("区", "组", children = listOf(board)))
        val item = ThreadItem("7", "新讨论", "用户", "9", 0, replies = 0)
        val repo = mockk<NgaRepository>()
        every { repo.latestHistory() } returns flowOf(emptyList())
        every { repo.favoriteBoards() } returns flowOf(listOf(board))
        coEvery { repo.fetchCategory() } coAnswers { Result.success(directory.await()) }
        coEvery { repo.cachedCategory() } returns groups
        coEvery { repo.cachedDiscussions(board) } returns null
        coEvery { repo.getThreads("12", null, 1) } returns ThreadPage(listOf(item))
        val vm = DiscoverViewModel(repo)
        runCurrent()
        assertEquals(listOf(item), (vm.state.value as DiscoverState.Ready).discussions)
        directory.complete(groups)
        runCurrent()
        assertFalse((vm.state.value as DiscoverState.Ready).discussionLoading)
        coVerify(exactly = 1) { repo.getThreads("12", null, 1) }
    }

    @Test fun ordinaryLoginRetryNeverClearsTheExistingWebAccount() = runTest {
        val helper = mockk<LoginHelper>()
        val prefs = mockk<UserPreferences>()
        every { prefs.ngaDomain } returns flowOf("bbs.nga.cn")
        coEvery { helper.syncAuthCookies() } throws IllegalStateException() andThen Unit
        val vm = LoginViewModel(helper, prefs)
        vm.prepareLogin(false)
        runCurrent()
        assertFalse(vm.webReady.value)
        vm.retryLogin()
        runCurrent()
        assertTrue(vm.webReady.value)
        coVerify(exactly = 0) { helper.prepareAdditionalLogin() }
    }

    @Test fun editorCannotLoadWithStaleCookiesAndRetriesOnce() = runTest {
        val helper = mockk<LoginHelper>()
        coEvery { helper.syncAuthCookies() } throws IllegalStateException() andThen Unit
        val vm = WebEditorViewModel(SavedStateHandle(), helper)
        runCurrent()
        assertTrue(vm.syncFailed.value)
        assertFalse(vm.cookiesReady.value)
        vm.syncCookies()
        vm.syncCookies()
        runCurrent()
        assertFalse(vm.syncFailed.value)
        assertTrue(vm.cookiesReady.value)
        coVerify(exactly = 2) { helper.syncAuthCookies() }
    }
}
