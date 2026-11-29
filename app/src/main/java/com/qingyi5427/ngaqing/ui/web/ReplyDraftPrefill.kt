package com.qingyi5427.ngaqing.ui.web

import android.os.Bundle
import com.qingyi5427.ngaqing.data.local.NgaDomains
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

internal const val ADVANCED_REPLY_DRAFT = "advancedReplyDraft"
internal const val RESUME_NATIVE_REPLY = "resumeNativeReply"

internal fun advancedReplyHandoff(fid: String, tid: String, pid: String?, quote: Boolean, body: String): Bundle =
    Bundle().apply {
        putString("fid", fid)
        putString("tid", tid)
        putString("pid", pid.orEmpty().ifBlank { "0" })
        putString("action", if (quote && !pid.isNullOrBlank()) "quote" else "reply")
        putString("body", body)
    }

internal data class ReplyEditorTarget(val origin: String, val action: String, val fid: String, val tid: String, val pid: String) {
    fun matches(rawUrl: String?): Boolean = from(rawUrl) == this

    fun handedOffDraft(bundle: Bundle?): String? =
        bundle?.takeIf { it.getString("fid") == fid && it.getString("tid") == tid && it.getString("pid") == pid &&
            it.getString("action") == action }?.getString("body")?.takeIf(String::isNotBlank)

    companion object {
        fun from(rawUrl: String?): ReplyEditorTarget? {
            val url = rawUrl?.toHttpUrlOrNull() ?: return null
            if (!url.isHttps || url.port != 443 || !NgaDomains.isForumHost(url.host) ||
                url.encodedPath != "/post.php" || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
            val action = url.singleParam("action")?.takeIf { it == "reply" || it == "quote" } ?: return null
            val fid = url.singleParam("fid")?.takeIf { it.isNotBlank() } ?: return null
            val tid = url.singleParam("tid")?.takeIf { it.isNotBlank() } ?: return null
            val pid = if ("pid" in url.queryParameterNames) url.singleParam("pid") ?: return null else "0"
            return ReplyEditorTarget("https://${url.host}", action, fid, tid, pid)
        }

        private fun HttpUrl.singleParam(name: String): String? = queryParameterValues(name).singleOrNull()
    }
}

/** Only writes the standard NGA reply textarea after checking the active document and its form. */
internal fun replyDraftPrefillScript(target: ReplyEditorTarget, body: String): String = """
    (() => {
      const same = (url, name, expected, fallback) => {
        const values = url.searchParams.getAll(name);
        return values.length === 0 ? fallback === expected : values.length === 1 && values[0] === expected;
      };
      const url = new URL(location.href);
      const origin = ${JSONObject.quote(target.origin)};
      if (url.origin !== origin || url.pathname !== '/post.php' ||
          !same(url, 'action', ${JSONObject.quote(target.action)}) ||
          !same(url, 'fid', ${JSONObject.quote(target.fid)}) ||
          !same(url, 'tid', ${JSONObject.quote(target.tid)}) ||
          !same(url, 'pid', ${JSONObject.quote(target.pid)}, '0')) return 'other-page';
      const field = document.querySelector('textarea[name="post_content"]');
      if (!field || !field.form) return 'waiting';
      const formUrl = new URL(field.form.getAttribute('action') || location.href, location.href);
      if (formUrl.origin !== origin || formUrl.pathname !== '/post.php') return 'other-page';
      const fieldMatches = (name, expected) => {
        const value = field.form.elements.namedItem(name);
        return (!formUrl.searchParams.has(name) || same(formUrl, name, expected)) &&
            (!value || value.value === expected);
      };
      if (!fieldMatches('action', ${JSONObject.quote(target.action)}) ||
          !fieldMatches('fid', ${JSONObject.quote(target.fid)}) ||
          !fieldMatches('tid', ${JSONObject.quote(target.tid)}) ||
          !fieldMatches('pid', ${JSONObject.quote(target.pid)})) return 'other-page';
      if (field.dataset.ngaqingReplyPrefilled === '1') return 'done';
      const draft = ${JSONObject.quote(body).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")};
      if (field.value === draft || field.value.endsWith('\n' + draft)) return 'done';
      if (field.value !== field.defaultValue) return 'edited';
      field.dataset.ngaqingReplyPrefilled = '1';
      field.value = (field.value.trim() ? field.value + (field.value.endsWith('\n') ? '' : '\n') : '') + draft;
      field.dispatchEvent(new Event('input', { bubbles: true }));
      return 'done';
    })()
""".trimIndent()
