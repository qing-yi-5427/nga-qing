package com.qingyi5427.ngaqing.ui.discover

import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.ThreadPage
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class DiscoverDeliveryTest {
    private val repo = mockk<NgaRepository>()
    private val first = Board("10", "默认")
    private val favorite = Board("20", "收藏")
    private val groups = listOf(BoardGroup("区", "组", children = listOf(first, favorite)))
    private val item = ThreadItem("7", "讨论", "用户", "9", 0, replies = 0)

    @Before fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { repo.latestHistory() } returns flowOf(emptyList())
        every { repo.favoriteBoards() } returns flowOf(emptyList())
    }

    @After fun teardown() = Dispatchers.resetMain()

    @Test fun freshDirectoryAndTopicsDoNotWaitForTwoSlowRoomReads() = runTest {
        coEvery { repo.cachedCategory() } coAnswers { delay(2_000); emptyList() }
        coEvery { repo.fetchCategory() } coAnswers { delay(80); Result.success(groups) }
        coEvery { repo.cachedDiscussions(first) } coAnswers {
            delay(2_000)
            ThreadPage(listOf(item.copy(tid = "stale")), fromCache = true)
        }
        coEvery { repo.getThreads("10", null, 1) } coAnswers { delay(100); ThreadPage(listOf(item)) }
        val vm = DiscoverViewModel(repo)
        advanceTimeBy(180)
        runCurrent()
        val ready = vm.state.value as DiscoverState.Ready
        assertEquals(listOf(item), ready.discussions)
        assertFalse(ready.discussionLoading)
        advanceTimeBy(4_000)
        assertEquals(ready, vm.state.value)
        coVerify(exactly = 1) { repo.getThreads("10", null, 1) }
    }

    @Test fun freshBoardsAreVisibleWhileWaitingForTheRealFavorite() = runTest {
        every { repo.favoriteBoards() } returns flow { delay(500); emit(listOf(favorite)) }
        coEvery { repo.cachedCategory() } returns emptyList()
        coEvery { repo.fetchCategory() } coAnswers { delay(50); Result.success(groups) }
        coEvery { repo.cachedDiscussions(favorite) } returns null
        coEvery { repo.getThreads("20", null, 1) } returns ThreadPage(listOf(item))
        val vm = DiscoverViewModel(repo)
        advanceTimeBy(51)
        assertEquals(listOf(first, favorite), (vm.state.value as DiscoverState.Ready).boards)
        advanceTimeBy(450)
        assertEquals(favorite, (vm.state.value as DiscoverState.Ready).discussionBoard)
        coVerify(exactly = 0) { repo.getThreads("10", null, 1) }
    }

    @Test fun replacingABoardCancelsItsOldRequestAndCannotRelabelItsPreview() = runTest {
        coEvery { repo.cachedCategory() } returns groups
        coEvery { repo.fetchCategory() } coAnswers {
            delay(50)
            Result.success(listOf(BoardGroup("区", "组", children = listOf(favorite))))
        }
        coEvery { repo.cachedDiscussions(first) } returns ThreadPage(listOf(item), fromCache = true)
        coEvery { repo.cachedDiscussions(favorite) } returns null
        coEvery { repo.getThreads("10", null, 1) } coAnswers { delay(500); ThreadPage(listOf(item)) }
        coEvery { repo.getThreads("20", null, 1) } returns ThreadPage(error = "offline")
        val vm = DiscoverViewModel(repo)
        runCurrent()
        assertEquals(listOf(item), (vm.state.value as DiscoverState.Ready).discussions)
        advanceTimeBy(501)
        val ready = vm.state.value as DiscoverState.Ready
        assertEquals(favorite, ready.discussionBoard)
        assertTrue(ready.discussions.isEmpty())
        assertEquals("offline", ready.discussionError)
    }

    @Test fun cachedPreviewSurvivesOfflineThenYieldsToSuccessfulEmptyPageOnRetry() = runTest {
        coEvery { repo.cachedCategory() } coAnswers { delay(20); groups }
        coEvery { repo.fetchCategory() } returns Result.failure(IllegalStateException("offline"))
        coEvery { repo.cachedDiscussions(first) } returns ThreadPage(listOf(item), fromCache = true, cachedAt = 123L)
        coEvery { repo.getThreads("10", null, 1) } coAnswers {
            delay(500)
            ThreadPage(error = "offline")
        }
        val vm = DiscoverViewModel(repo)
        advanceTimeBy(21)
        val preview = vm.state.value as DiscoverState.Ready
        assertTrue(preview.fromCache && preview.discussionLoading)
        assertEquals(123L, preview.cachedAt)
        advanceTimeBy(500)
        assertEquals(listOf(item), (vm.state.value as DiscoverState.Ready).discussions)
        coEvery { repo.getThreads("10", null, 1) } returns ThreadPage()
        vm.refresh()
        runCurrent()
        val ready = vm.state.value as DiscoverState.Ready
        assertTrue(ready.discussions.isEmpty())
        assertFalse(ready.fromCache || ready.discussionLoading)
    }
}
