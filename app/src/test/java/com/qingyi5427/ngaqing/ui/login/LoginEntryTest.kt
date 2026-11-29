package com.qingyi5427.ngaqing.ui.login

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.ui.theme.NgaQingTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Checks the fixed official login entry and native shell; it does not sign in to NGA. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w320dp-h480dp")
class LoginEntryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun allSelectedForumDomainsUseOnlyTheFixedOfficialLoginAction() {
        NgaDomains.options.forEach { option ->
            assertEquals(
                "https://${option.host}/nuke.php?__lib=login&__act=account&login",
                trustedLoginPageUrl(option.host)
            )
        }
        assertEquals(
            trustedLoginPageUrl(NgaDomains.DEFAULT_HOST),
            trustedLoginPageUrl("https://bbs.nga.cn.evil.example/nuke.php?__act=other")
        )
        assertEquals(
            trustedLoginPageUrl(NgaDomains.DEFAULT_HOST),
            trustedLoginPageUrl("http://not-nga.example/")
        )
    }

    @Test fun preparationHelpRefreshErrorAndCaptureRemainReachable() {
        val loginState = MutableStateFlow<LoginState>(LoginState.Idle)
        val webReadyState = MutableStateFlow(false)
        val domain = MutableStateFlow("ngabbs.com")
        val model = mockk<LoginViewModel>(relaxed = true) {
            every { state } returns loginState
            every { webReady } returns webReadyState
            every { ngaDomain } returns domain
        }
        compose.setContent {
            NgaQingTheme { LoginScreen(rememberNavController(), viewModel = model) }
        }
        compose.onNodeWithText("正在准备登录环境").assertIsDisplayed()
        compose.runOnIdle { webReadyState.value = true }
        compose.onNodeWithText("扫码登录").performClick()
        compose.waitForIdle()
        compose.runOnUiThread {
            assertEquals("https://ngabbs.com/nuke.php?__lib=login&__act=account&qrlogin",
                findWebView(compose.activity.window.decorView)?.url)
        }
        compose.onNodeWithText("用户协议").performClick()
        compose.waitForIdle()
        compose.runOnUiThread {
            assertEquals("https://ngabbs.com/misc/agreement.html", findWebView(compose.activity.window.decorView)?.url)
        }
        compose.onNodeWithText("登录").performClick()
        compose.onNodeWithText("账号密码").performClick()
        compose.waitForIdle()
        compose.runOnUiThread {
            val web = findWebView(compose.activity.window.decorView)
                ?: error("Prepared login page has no WebView")
            assertEquals(trustedLoginPageUrl("ngabbs.com"), web.url)
        }
    }

    @Test fun leavingAddAccountLoginRestoresSavedWebCookies() {
        var visible by mutableStateOf(true)
        val model = mockk<LoginViewModel>(relaxed = true) {
            every { state } returns MutableStateFlow<LoginState>(LoginState.Idle)
            every { webReady } returns MutableStateFlow(false)
            every { ngaDomain } returns MutableStateFlow(NgaDomains.DEFAULT_HOST)
        }
        compose.setContent {
            NgaQingTheme {
                if (visible) LoginScreen(rememberNavController(), addingAccount = true, viewModel = model)
            }
        }
        compose.waitForIdle()
        verify(exactly = 1) { model.prepareLogin(true) }
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        verify(exactly = 1) { model.restoreSavedCookies() }
    }

    private fun findWebView(view: View): WebView? = when (view) {
        is WebView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findWebView(view.getChildAt(it)) }
        else -> null
    }
}
