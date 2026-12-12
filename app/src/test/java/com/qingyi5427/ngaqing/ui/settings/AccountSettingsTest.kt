package com.qingyi5427.ngaqing.ui.settings

import com.qingyi5427.ngaqing.data.local.ReadingDockMode
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSettingsTest {
    @Before fun setup() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun teardown() = Dispatchers.resetMain()

    private fun preferences() = mockk<UserPreferences> {
        every { themeMode } returns flowOf("light")
        every { ngaDomain } returns flowOf("bbs.nga.cn")
        every { blacklistUsers } returns flowOf(emptySet())
        every { blacklistKeywords } returns flowOf(emptySet())
        every { readingTextScale } returns flowOf(1f)
        every { readingLineSpacing } returns flowOf(1f)
        every { showSignatures } returns flowOf(true)
        every { readingDockMode } returns flowOf(ReadingDockMode.AUTO)
        every { accounts } returns flowOf(emptyList())
        every { uid } returns flowOf("A")
    }

    @Test fun accountChangesGuardDuplicateClicksAndDoNotDiscloseCookieErrors() = runTest {
        val helper = mockk<LoginHelper>()
        coEvery { helper.removeAccount("B") } throws IllegalStateException("private-cookie")
        coEvery { helper.switchAccount("B") } returns false
        coEvery { helper.clearAuth() } throws IllegalStateException("private-cookie")
        val vm = SettingsViewModel(preferences(), helper, mockk())
        vm.removeAccount("B")
        vm.removeAccount("B")
        assertTrue(vm.accountBusy.value)
        runCurrent()
        coVerify(exactly = 1) { helper.removeAccount("B") }
        assertFalse(vm.accountBusy.value)
        assertFalse(requireNotNull(vm.accountIssue.value).contains("private-cookie"))
        vm.dismissAccountIssue()
        assertNull(vm.accountIssue.value)
        vm.switchAccount("B")
        runCurrent()
        assertNotNull(vm.accountIssue.value)
        vm.dismissAccountIssue()
        vm.logout()
        runCurrent()
        assertNotNull(vm.accountIssue.value)
        assertFalse(vm.accountBusy.value)
    }

    @Test fun cookieCallbackTimeoutReleasesSettingsAndNeverReplaysTheWrite() = runTest {
        val prefs = preferences()
        val helper = mockk<LoginHelper>()
        coEvery { prefs.setNgaDomain(any()) } returns Unit
        coEvery { helper.syncAuthCookies() } coAnswers { withTimeout(10) { delay(100) } }
        val vm = SettingsViewModel(prefs, helper, mockk())
        vm.setNgaDomain("nga.178.com")
        runCurrent()
        assertTrue(vm.accountBusy.value)
        advanceTimeBy(11)
        runCurrent()
        assertTrue(vm.accountIssue.value.orEmpty().contains("超时"))
        assertFalse(vm.accountBusy.value)
        coVerify(exactly = 1) { prefs.setNgaDomain(any()) }
        coVerify(exactly = 1) { helper.syncAuthCookies() }
    }

    @Test fun queuedActionCannotUseAChangedSessionEvenIfTheUidIsTheSame() = runBlocking {
        val before = RequestPreferences("A", "old", "bbs.nga.cn", 1)
        val changed = before.copy(cid = "new", revision = 3)
        val prefs = preferences()
        coEvery { prefs.requestPreferences() } returnsMany List(4) { listOf(before, changed) }.flatten()
        val login = LoginHelper(prefs)
        suspend fun mustAbort(action: suspend () -> Unit) {
            val failure = runCatching { action() }.exceptionOrNull()
            assertTrue(failure is IllegalStateException && failure.message == "账号已切换，请重试")
        }
        mustAbort { login.prepareAdditionalLogin() }
        mustAbort { login.syncAuthCookies() }
        mustAbort { login.clearAuth() }
        mustAbort { login.removeAccount("B") }
        coVerify(exactly = 0) { prefs.clearAuth() }
        coVerify(exactly = 0) { prefs.removeAccount(any()) }
    }
}
