package com.qingyi5427.ngaqing.ui.login

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import com.qingyi5427.ngaqing.ui.chrome.AppTopBar
import com.qingyi5427.ngaqing.ui.design.NgaStatePanel
import com.qingyi5427.ngaqing.data.local.NgaDomains

private enum class LoginTab(val title: String, val path: String) {
    ACCOUNT("登录", "nuke.php?__lib=login&__act=account&login"),
    AGREEMENT("用户协议", "misc/agreement.html"),
    PRIVACY("隐私政策", "misc/privacy.html")
}

internal fun trustedLoginPageUrl(host: String?): String = NgaDomains.url(host, LoginTab.ACCOUNT.path)

private fun trustedNavigation(uri: android.net.Uri): Boolean {
    val host = uri.host.orEmpty().lowercase()
    return uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) &&
        (listOf("nga.cn", "ngabbs.com", "ngacn.cc").any { host == it || host.endsWith(".$it") } ||
            host in setOf("nga.178.com", "passport.178.com", "login.178.com", "account.178.com"))
}

@Composable
fun LoginScreen(nav: NavHostController, addingAccount: Boolean = false, viewModel: LoginViewModel = hiltViewModel()) {
    val ready by viewModel.webReady.collectAsStateWithLifecycle()
    val domain by viewModel.ngaDomain.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LoginTab.ACCOUNT) }
    var qr by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val url = NgaDomains.url(domain, if (qr && tab == LoginTab.ACCOUNT)
        "nuke.php?__lib=login&__act=account&qrlogin" else tab.path)
    var failure by remember(url, revision) { mutableStateOf<String?>(null) }
    var loading by remember(url, revision) { mutableStateOf(true) }
    val retry = { viewModel.retryLogin(); revision++; Unit }
    LaunchedEffect(addingAccount) { viewModel.prepareLogin(addingAccount) }
    DisposableEffect(addingAccount) { onDispose { if (addingAccount) viewModel.restoreSavedCookies() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, ready, tab, revision, failure) {
        if (ready && tab == LoginTab.ACCOUNT && failure == null) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.checkPassport()
                    delay(600)
                }
            }
        }
    }
    LaunchedEffect(ready, url, revision, loading, failure) {
        if (ready && loading && failure == null) {
            delay(24_000)
            failure = "页面连接超时"
            loading = false
        }
    }
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing, topBar = {
        AppTopBar(title = if (addingAccount) "添加 NGA 账号" else "登录 NGA",
            navigationIcon = if (addingAccount || nav.previousBackStackEntry != null) {
                { IconButton(onClick = { nav.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                } }
            } else null, actions = {
                IconButton(onClick = retry) { Icon(Icons.Filled.Refresh, "刷新页面") }
            })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            if (tab == LoginTab.ACCOUNT) LoginChoices(listOf("账号密码", "扫码登录"), if (qr) 1 else 0) { qr = it == 1 }
            if (state is LoginState.Checking) Text("正在验证 NGA 账号", Modifier.padding(horizontal = 16.dp))
            (state as? LoginState.Error)?.let { TextButton(onClick = retry) { Text(it.msg + " · 重试") } }
            Box(Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = "NGA 登录网页区域" }, contentAlignment = Alignment.Center) {
                if (!ready) {
                    if (state !is LoginState.Error) Text("正在准备登录环境")
                } else if (failure != null) NgaStatePanel(title = failure.orEmpty(), actionLabel = "重试", onAction = retry)
                else key(url, revision) {
                    AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
                        WebView(context).apply applyWebView@{
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(this@applyWebView, true)
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    if (!request.isForMainFrame || trustedNavigation(request.url)) return false
                                    failure = "登录页面跳转到了不支持的地址"
                                    return true
                                }
                                override fun onPageFinished(view: WebView, address: String) {
                                    if (failure != null) return
                                    if (address == url && tab == LoginTab.ACCOUNT) {
                                        view.evaluateJavascript(fitLoginPage, null)
                                        if (!qr) { showPasswordForm(view) { loading = false }; return }
                                    } else if (address == url) {
                                        val document = if (tab == LoginTab.PRIVACY) "privacy" else "agreement"
                                        view.evaluateJavascript("document.body.innerText.trim()") { value ->
                                            val path = value.trim('"')
                                            if (view.isAttachedToWindow && path.matches(Regex("legal/[0-9]{1,6}/$document[.]html")))
                                                view.loadUrl(NgaDomains.url(domain, "misc/$path"))
                                        }
                                    }
                                    loading = false
                                }
                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (request.isForMainFrame || request.url.path == "/nuke/account_copy.html")
                                        failure = "登录网页加载失败（${error.errorCode}）"
                                }
                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                                    if (request.isForMainFrame || request.url.path == "/nuke/account_copy.html")
                                        failure = "登录网页返回 HTTP ${response.statusCode}"
                                }
                                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                    failure = "登录网页已关闭"
                                    return true
                                }
                            }
                            loadUrl(url)
                        }
                    }, onRelease = { it.stopLoading(); it.destroy() })
                    if (loading) CircularProgressIndicator()
                }
            }
            LoginChoices(LoginTab.entries.map { it.title }, tab.ordinal) { tab = LoginTab.entries[it] }
        }
    }
}

@Composable
private fun LoginChoices(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = index == selected, onClick = { choose(index) }, label = { Text(label, maxLines = 1) })
        }
    }
}

private const val fitLoginPage = """
    (() => {
        const viewport = document.querySelector('meta[name="viewport"]');
        if (viewport) viewport.content = 'width=device-width, initial-scale=1';
        if (document.getElementById('nga-qing-login-layout')) return;
        const style = document.createElement('style');
        style.id = 'nga-qing-login-layout';
        style.textContent = `
            html, body { width: 100% !important; height: var(--login-viewport-height) !important;
                         margin: 0 !important; background: white !important; }
            #iff { display: block !important; width: min(100%, 520px) !important;
                   height: var(--login-viewport-height) !important; margin: 0 auto !important; }
        `;
        const resize = () => document.documentElement.style.setProperty(
            '--login-viewport-height', Math.max(1, window.innerHeight) + 'px');
        resize();
        document.head.appendChild(style);
        window.addEventListener('resize', resize, { passive: true });
    })()
"""

private fun showPasswordForm(view: WebView, attempt: Int = 0, ready: () -> Unit) {
    if (attempt >= 52 || !view.isAttachedToWindow) return
    view.evaluateJavascript("""
        (() => {
            const frame = document.querySelector('#iff');
            const doc = frame?.contentDocument;
            if (!doc || doc.location.pathname !== '/nuke/account_copy.html' ||
                frame.getBoundingClientRect().height <= 1) return false;
            if (doc.querySelector('input[type=password]')) return true;
            const link = [...doc.links].find(a => a.textContent.trim() === '使用密码登录');
            if (link) {
                link.click();
                if (!doc.querySelector('input[type=password]')) frame.contentWindow._loginUI?.();
            }
            return !!doc.querySelector('input[type=password]');
        })()
    """.trimIndent()) { result ->
        if (result == "true") ready()
        else view.postDelayed({ showPasswordForm(view, attempt + 1, ready) }, 400)
    }
}
