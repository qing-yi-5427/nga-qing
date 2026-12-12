package com.qingyi5427.ngaqing.data.remote

import android.webkit.CookieManager
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.UserPreferences
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

internal data class NgaPassportCookies(val uid: String = "", val cid: String = "")

/**
 * CookieManager may return both a host cookie and NGA's parent-domain guest cookie with
 * the same name. A real NGA UID is numeric; never let the guest marker replace it.
 */
internal fun parseNgaPassportCookies(raw: String): NgaPassportCookies {
    val uids = mutableListOf<String>()
    val cids = mutableListOf<String>()
    raw.split(";").forEach { part ->
        val kv = part.trim().split("=", limit = 2)
        if (kv.size != 2 || kv[1].isBlank()) return@forEach
        when (kv[0]) {
            "ngaPassportUid" -> uids += kv[1]
            "ngaPassportCid" -> cids += kv[1]
        }
    }
    val accountUids = uids.filter { it.length in 1..20 && it.all { digit -> digit in '0'..'9' } }.distinct()
    val accountCids = cids.distinct()
    return if (accountUids.size == 1 && accountCids.size == 1) {
        NgaPassportCookies(accountUids.single(), accountCids.single())
    } else {
        NgaPassportCookies()
    }
}

/** A redirected WebView URL is eligible only when it is an exact HTTPS forum origin. */
internal fun loginCaptureUrls(extraUrls: List<String>): List<String> =
    extraUrls.mapNotNull { value ->
        value.toHttpUrlOrNull()?.takeIf(NgaAuthPolicy::isLoginUrl)?.let { url ->
            url.newBuilder().query(null).fragment(null).build().toString()
        }
    }.distinct()

internal fun hasConflictingPassportCookies(raw: String, uid: String, cid: String): Boolean =
    raw.split(";").any { part ->
        val pair = part.trim().split("=", limit = 2)
        pair.size == 2 && when (pair[0]) {
            "ngaPassportUid" -> pair[1].all(Char::isDigit) && pair[1] != uid
            "ngaPassportCid" -> pair[1] != cid
            else -> false
        }
    }

/**
 * Reads NGA passport cookies from the system CookieManager after the user logs in
 * via the WebView, then persists them through [UserPreferences].
 *
 * NGA 的帖子文字走 OkHttp（由 [NgaInterceptor] 自动带 cookie），但帖子正文里的图片是
 * WebView 自己发起的请求，必须依靠系统 [CookieManager] 里的 passport cookie。因此登录
 * 成功后要把 uid/cid 写回 CookieManager，并覆盖到图片子域名；否则图片会 403/裂图。
 */
@Singleton
class LoginHelper @Inject constructor(
    private val prefs: UserPreferences
) {
    private val transactions = AuthTransactionRunner()

    // Candidate credentials must never enter the active account interceptor or follow redirects.
    private val verificationClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .followRedirects(false).callTimeout(9, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    private fun verifyPassport(host: String, passport: NgaPassportCookies): String {
        fun read(path: String, post: Boolean = false): String {
            val request = okhttp3.Request.Builder().url(NgaDomains.url(host, path))
                .header("User-Agent", NgaInterceptor.UA)
                .header("Referer", NgaDomains.origin(host) + "/")
                .header("Cookie", "ngaPassportUid=${passport.uid}; ngaPassportCid=${passport.cid}")
            if (post) request.post(okhttp3.FormBody.Builder().build())
            return verificationClient.newCall(request.build()).execute().use { response ->
                check(response.isSuccessful)
                val body = requireNotNull(response.body)
                val charset = body.contentType()?.charset() ?: java.nio.charset.Charset.forName("GBK")
                body.bytes().toString(charset).trim().removePrefix("window.script_muti_get_var_store=")
                    .replace("/*\$js\$*/", "").trimEnd(';')
            }
        }
        com.qingyi5427.ngaqing.data.repository.parseServerFavoriteFolderPage(
            read("nuke.php?__lib=topic_favor_v2&__act=list_folder&page=1&__output=8", post = true))
        val data = org.json.JSONObject(read("nuke.php?__lib=ucp&__act=get&uid=${passport.uid}&__output=8"))
            .getJSONObject("data")
        val user = data.optJSONObject("0") ?: data
        check(user.getString("uid") == passport.uid)
        return user.optString("username").ifBlank { passport.uid }
    }

    /** Hosts that may hold the NGA passport cookies. */
    private val hosts = NgaDomains.options.map { NgaDomains.origin(it.host) }

    /**
     * Hosts that need the passport cookie for WebView image requests.
     * 主站和附件/表情图床都要写，避免某些子域名读不到 cookie 导致图片裂图。
     */
    private val cookieHosts = listOf(
        *hosts.toTypedArray(),
        "https://img.nga.cn",
        "https://img4.nga.cn",
        "https://img9.nga.cn"
    ).distinct()

    /**
     * Reads NGA passport cookies from the system CookieManager and persists them.
     *
     * NGA's QR login only writes the passport cookies after the page is refreshed,
     * so we must re-check on every page load (see [extraUrls] for the live WebView URL).
     *
     * @param extraUrls additional URLs to read cookies from (e.g. the WebView's current
     *   page, which may differ from the hardcoded hosts after redirects).
     * @return true if valid uid + cid cookies were found and saved.
     */
    suspend fun captureAndSave(extraUrls: List<String> = emptyList(), onCandidate: () -> Unit = {}): Boolean {
        val caller = kotlinx.coroutines.currentCoroutineContext()
        val snapshot = prefs.requestPreferencesOrNull() ?: prefs.requestPreferences()
        val expectedRevision = snapshot.revision
        return transactions.run {
            if (prefs.requestPreferencesOrNull()?.revision != expectedRevision) return@run false
            val cm = CookieManager.getInstance()
            var captured = NgaPassportCookies()
            for (url in (loginCaptureUrls(extraUrls) + hosts + "https://nga.cn").distinct()) {
                val cookie = cm.getCookie(url) ?: continue
                val parsed = parseNgaPassportCookies(cookie)
                if (parsed.uid.isNotBlank() && parsed.cid.isNotBlank()) {
                    captured = parsed
                    break
                }
            }
            if (captured.uid.isNotBlank() && captured.cid.isNotBlank()) {
                onCandidate()
                val name = verifyPassport(snapshot.ngaDomain, captured)
                if (prefs.requestPreferences().revision != expectedRevision) return@run false
                caller.ensureActive()
                prefs.saveAuth(captured.uid, captured.cid, name)
                replaceCookiesWithCurrentAccount(cm)
                true
            } else {
                false
            }
        }
    }

    /**
     * 从持久化存储里把 passport cookie 同步回系统 CookieManager。
     * 在创建登录、阅读回退或高级编辑 WebView 前调用。
     */
    suspend fun syncAuthCookies() {
        val expectedRevision = prefs.requestPreferences().revision
        transactions.run {
            requireCurrentRevision(expectedRevision)
            replaceCookiesWithCurrentAccount(CookieManager.getInstance())
            requireCurrentRevision(expectedRevision)
        }
    }

    private suspend fun requireCurrentRevision(expected: Long) {
        check(prefs.requestPreferences().revision == expected) { "账号已切换，请重试" }
    }

    /** 同时清除原生请求凭证与 WebView cookie，避免退出后被旧 cookie 自动登录。 */
    suspend fun clearAuth() {
        val expectedRevision = prefs.requestPreferences().revision
        transactions.run {
            // A delayed logout must never delete the next account's credentials.
            requireCurrentRevision(expectedRevision)
            prefs.clearAuth()
            removeCookies(CookieManager.getInstance())
        }
    }

    /** 为添加另一个账号清理网页会话，但保留 DataStore 中已有的账号列表。 */
    suspend fun prepareAdditionalLogin() {
        val expectedRevision = prefs.requestPreferences().revision
        transactions.run {
            requireCurrentRevision(expectedRevision)
            removeCookies(CookieManager.getInstance())
            requireCurrentRevision(expectedRevision)
        }
    }

    /** Switch the active identity and all WebView cookies as one serialized operation. */
    suspend fun switchAccount(uid: String): Boolean {
        val expectedRevision = prefs.requestPreferences().revision
        return transactions.run {
            if (prefs.requestPreferences().revision != expectedRevision) return@run false
            val switched = prefs.switchAccount(uid)
            if (switched) replaceCookiesWithCurrentAccount(CookieManager.getInstance())
            switched
        }
    }

    /** Remove an account and finish fallback selection and cookie sync before returning. */
    suspend fun removeAccount(uid: String) {
        val expectedRevision = prefs.requestPreferences().revision
        transactions.run {
            val current = prefs.requestPreferences()
            check(current.revision == expectedRevision) { "账号已切换，请重试" }
            val wasActive = current.uid == uid
            prefs.removeAccount(uid)
            if (wasActive) {
                prefs.accounts.first().firstOrNull()?.let { next ->
                    prefs.switchAccount(next.uid)
                }
            }
            replaceCookiesWithCurrentAccount(CookieManager.getInstance())
        }
    }

    private suspend fun replaceCookiesWithCurrentAccount(cm: CookieManager) {
        // Preserve WAF/captcha cookies while the account is unchanged. A conflicting old
        // passport needs a full reset because WebView does not expose cookie Path/Domain
        // attributes needed to delete every old variant safely.
        repeat(3) {
            val account = prefs.requestPreferences()
            val conflicting = cookieHosts.any { url ->
                cm.getCookie(url)?.let { raw ->
                    hasConflictingPassportCookies(raw, account.uid, account.cid)
                } ?: false
            }
            if (conflicting) removeCookies(cm)
            if (account.uid.isNotBlank() && account.cid.isNotBlank()) {
                syncCookiesToWebView(account.uid, account.cid)
            }
            if (prefs.requestPreferencesOrNull()?.revision == account.revision) return
            removeCookies(cm)
        }
        error("账号已切换，无法确认网页登录状态")
    }

    private suspend fun removeCookies(cm: CookieManager) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                cm.removeAllCookies {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
        runCatching { cm.flush() }
    }

    /**
     * CookieManager#setCookie accepts one Set-Cookie value, not an HTTP Cookie header.
     * UID and CID must therefore be written separately and awaited before a WebView loads.
     */
    private suspend fun syncCookiesToWebView(uid: String, cid: String) {
        val cm = CookieManager.getInstance()
        withContext(Dispatchers.Main.immediate) { cm.setAcceptCookie(true) }

        // NGA may create a persistent guest UID on .nga.cn. Host-only auth cookies do not
        // replace it, so both values are sent and read.php can treat the request as logged out.
        // Overwrite the parent-domain pair first so bbs.nga.cn and all image subdomains agree.
        setCookie(cm, "https://bbs.nga.cn", "ngaPassportUid=$uid; Domain=.nga.cn; Path=/; Secure; SameSite=Lax")
        setCookie(cm, "https://bbs.nga.cn", "ngaPassportCid=$cid; Domain=.nga.cn; Path=/; Secure; SameSite=Lax")

        for (host in cookieHosts) {
            setCookie(cm, host, "ngaPassportUid=$uid; Path=/; Secure; SameSite=Lax")
            setCookie(cm, host, "ngaPassportCid=$cid; Path=/; Secure; SameSite=Lax")
        }
        withContext(Dispatchers.IO) { runCatching { cm.flush() } }
    }

    private suspend fun setCookie(cm: CookieManager, url: String, value: String) =
        withContext(Dispatchers.Main.immediate) {
            val accepted = suspendCancellableCoroutine<Boolean> { continuation ->
                cm.setCookie(url, value) { success ->
                    if (continuation.isActive) continuation.resume(success)
                }
            }
            check(accepted) { "系统未能同步 NGA 登录状态" }
        }

    fun isLoggedInFlow() = prefs.isLoggedIn
}
