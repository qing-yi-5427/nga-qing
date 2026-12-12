package com.qingyi5427.ngaqing.ui.search

import com.qingyi5427.ngaqing.data.model.ThreadPage
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchSubmissionTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun samePendingQueryIsSharedButChangingScopeSubmitsImmediately() = runTest {
        val repo = mockk<NgaRepository>()
        val pending = CompletableDeferred<ThreadPage>()
        coEvery { repo.search("折叠", null, null) } coAnswers { pending.await() }
        coEvery { repo.search("折叠", "1", null) } returns ThreadPage()
        val vm = SearchViewModel(repo)
        vm.search("折叠")
        runCurrent()
        vm.search(" 折叠 ")
        runCurrent()
        coVerify(exactly = 1) { repo.search("折叠", null, null) }
        vm.search("折叠", "1")
        runCurrent()
        coVerify(exactly = 1) { repo.search("折叠", "1", null) }
        assertTrue(vm.uiState.value is SearchUiState.Success)
    }
}
