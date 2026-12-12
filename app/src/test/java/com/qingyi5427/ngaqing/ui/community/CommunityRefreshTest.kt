package com.qingyi5427.ngaqing.ui.community

import com.qingyi5427.ngaqing.data.local.RequestPreferences
import com.qingyi5427.ngaqing.data.model.CommunityItem
import com.qingyi5427.ngaqing.data.repository.NgaRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityRefreshTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun keepsRowsDuringRefreshAndFailureWithoutLeakingRowsToOtherTabs() = runTest {
        val repo = mockk<NgaRepository>()
        val owner = RequestPreferences("a", "cid", "nga.178.com", 1)
        val reminder = CommunityItem("1", "提醒", unread = true)
        every { repo.watchedThreads() } returns flowOf(emptyList())
        coEvery { repo.captureSession() } returns owner
        coEvery { repo.markNotificationRead("1", owner) } returns Unit
        coEvery { repo.notifications() } returns Result.success(listOf(reminder))
        val vm = CommunityViewModel(repo)
        runCurrent()

        val pending = CompletableDeferred<Result<List<CommunityItem>>>()
        coEvery { repo.notifications() } coAnswers { pending.await() }
        vm.refresh()
        runCurrent()
        vm.refresh()
        runCurrent()
        coVerify(exactly = 2) { repo.notifications() }
        assertEquals(CommunityState.Content(listOf(reminder), refreshing = true), vm.state.value)
        vm.markRead(reminder)
        runCurrent()
        pending.complete(Result.success(listOf(reminder)))
        runCurrent()
        val read = listOf(reminder.copy(unread = false))
        assertEquals(CommunityState.Content(read), vm.state.value)

        coEvery { repo.notifications() } returns Result.failure(IllegalStateException("offline"))
        vm.refresh()
        runCurrent()
        assertEquals(CommunityState.Content(read, refreshFailed = true), vm.state.value)
        coEvery { repo.privateMessages() } returns Result.failure(IllegalStateException("offline"))
        vm.select(CommunityTab.MESSAGES)
        assertTrue(vm.state.value is CommunityState.Loading)
        runCurrent()
        assertTrue(vm.state.value is CommunityState.Error)
    }
}
