package com.qingyi5427.ngaqing.data.local

import android.net.Uri

internal fun replyDraftKey(tid: String, pid: String?, quote: Boolean): String {
    val kind = if (pid.isNullOrBlank()) "topic" else if (quote) "quote" else "reply"
    return "reply-v2:${Uri.encode(tid)}:$kind:${Uri.encode(pid.orEmpty())}"
}
