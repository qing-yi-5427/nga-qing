package com.qingyi5427.ngaqing

import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.web.ReplyEditorTarget
import com.qingyi5427.ngaqing.ui.web.advancedReplyHandoff
import com.qingyi5427.ngaqing.ui.web.replyDraftPrefillScript
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdvancedReplyTest {
    @Test
    fun replyAndQuoteRoutesKeepTheExplicitActionAndTarget() {
        val reply = Routes.webReplyRoute("bbs.nga.cn", "7", "12", "34", quote = false)
        val quote = Routes.webReplyRoute("bbs.nga.cn", "7", "12", "34", quote = true)
        assertEquals("https://bbs.nga.cn/post.php?action=reply&fid=7&tid=12&pid=34", embeddedUrl(reply))
        assertEquals(QUOTE_URL, embeddedUrl(quote))
        val target = checkNotNull(ReplyEditorTarget.from(QUOTE_URL))
        assertTrue(target.matches(QUOTE_URL))
        assertFalse(target.matches(QUOTE_URL.replace("bbs.nga.cn", "ngabbs.com")))
        assertFalse(target.matches("$QUOTE_URL&pid=34"))
        assertFalse(target.matches(QUOTE_URL.replace("fid=7", "fid=8")))
        assertEquals("draft fixture", target.handedOffDraft(advancedReplyHandoff("7", "12", "34", true, "draft fixture")))
        assertEquals(null, target.handedOffDraft(advancedReplyHandoff("7", "12", "34", true, "")))
        assertEquals(null, target.handedOffDraft(advancedReplyHandoff("7", "12", "34", false, "different operation")))
        assertEquals(null, target.handedOffDraft(advancedReplyHandoff("8", "12", "34", true, "different board")))
    }

    @Test
    fun webViewRetainsSitePrefixAndPrefillsOnceWithoutSubmitting() = runBlocking {
        withPage(QUOTE_URL, FORM) { web ->
            val target = checkNotNull(ReplyEditorTarget.from(QUOTE_URL))
            val body = "测试 UTF-8 \u2028 \"quoted\"\nsecond line"
            val script = replyDraftPrefillScript(target, body)
            assertEquals("\"done\"", evaluate(web, script))
            assertEquals("[quote]server prefix[/quote]\n$body", JSONTokener(evaluate(web, FIELD)).nextValue())
            evaluate(web, "$FIELD = 'user edited'")
            assertEquals("\"done\"", evaluate(web, script))
            assertEquals("\"user edited\"", evaluate(web, FIELD))
            assertEquals("0", evaluate(web, "window.submits"))
        }
    }

    @Test
    fun webViewWaitsForLateFormAndRefusesOtherPagesTargetsAndEdits() = runBlocking {
        val target = checkNotNull(ReplyEditorTarget.from(QUOTE_URL))
        val script = replyDraftPrefillScript(target, "draft text")
        withPage(QUOTE_URL, "<html><body><div id='editor'></div></body></html>") { web ->
            assertEquals("\"waiting\"", evaluate(web, script))
            evaluate(web, "document.getElementById('editor').innerHTML = ${JSONObject.quote(FORM)}")
            assertEquals("\"done\"", evaluate(web, script))
            assertEquals("\"[quote]server prefix[/quote]\\ndraft text\"", evaluate(web, FIELD))
        }
        withPage(QUOTE_URL, FORM) { web ->
            evaluate(web, "$FIELD = 'already typed'")
            assertEquals("\"edited\"", evaluate(web, script))
            assertEquals("\"already typed\"", evaluate(web, FIELD))
        }
        for (url in listOf(QUOTE_URL.replace("pid=34", "pid=35"), QUOTE_URL.replace("bbs.nga.cn", "outside.invalid"))) {
            withPage(url, FORM) { web ->
                assertEquals("\"other-page\"", evaluate(web, script))
                assertEquals("\"[quote]server prefix[/quote]\"", evaluate(web, FIELD))
            }
        }
        withPage(QUOTE_URL, FORM.replace("name='pid' value='34'", "name='pid' value='99'")) { web ->
            assertEquals("\"other-page\"", evaluate(web, script))
            assertEquals("\"[quote]server prefix[/quote]\"", evaluate(web, FIELD))
        }
    }

    private suspend fun withPage(url: String, html: String, block: suspend (WebView) -> Unit) {
        val finished = CompletableDeferred<Unit>()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = withContext(Dispatchers.Main) {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        finished.complete(Unit)
                    }
                }
                loadDataWithBaseURL(url, html, "text/html", "UTF-8", null)
            }
        }
        try {
            withTimeout(8_000) { finished.await() }
            block(view)
        } finally {
            withContext(Dispatchers.Main) { view.destroy() }
        }
    }

    private suspend fun evaluate(view: WebView, script: String): String {
        val result = CompletableDeferred<String>()
        withContext(Dispatchers.Main) { view.evaluateJavascript(script) { result.complete(it) } }
        return withTimeout(8_000) { result.await() }
    }

    private fun embeddedUrl(route: String): String? =
        Uri.parse("https://fixture.invalid/$route").getQueryParameter("url")

    private companion object {
        const val QUOTE_URL = "https://bbs.nga.cn/post.php?action=quote&fid=7&tid=12&pid=34"
        const val FIELD = "document.querySelector('textarea').value"
        const val FORM = """<script>window.submits = 0;</script>
            <form action="/post.php" onsubmit="window.submits++; return false;">
              <input type="hidden" name='fid' value='7'>
              <input type="hidden" name='tid' value='12'>
              <input type="hidden" name='pid' value='34'>
              <input type="hidden" name='action' value='quote'>
              <textarea name="post_content">[quote]server prefix[/quote]</textarea>
            </form>"""
    }
}
