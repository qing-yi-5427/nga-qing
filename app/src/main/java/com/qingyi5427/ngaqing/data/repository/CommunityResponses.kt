package com.qingyi5427.ngaqing.data.repository

import android.text.Html
import com.qingyi5427.ngaqing.data.model.CommunityItem
import com.qingyi5427.ngaqing.data.model.PrivateMessagePage
import org.json.JSONArray
import org.json.JSONObject

internal fun stripTags(value: String): String =
    Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()

internal fun notificationItem(obj: JSONObject): CommunityItem? {
    val numbered = obj.has("9") && obj.has("6")
    val type = obj.optInt(if (numbered) "0" else "type")
    val tid = if (numbered) obj.optString("6") else obj.optString("tid", obj.optString("topic_id"))
    val pid = if (numbered) {
        if (type == 17) obj.optString("8") else obj.optString("7", obj.optString("8"))
    } else obj.optString("pid", obj.optString("post_id"))
    val at = if (numbered) obj.optLong("9") else obj.optLong("time", obj.optLong("postdate"))
    val actor = if (numbered) obj.optString("2") else obj.optString("username", obj.optString("author"))
    val rawTitle = if (numbered) obj.optString("5") else obj.optString("subject", obj.optString("title"))
    val title = stripTags(rawTitle)
    val summary = stripTags(obj.optString("content", obj.optString("message")))
    if (tid.isBlank() && title.isBlank() && summary.isBlank() && actor.isBlank()) return null
    val id = obj.optString("id").ifBlank { "$at-${obj.optString("0")}-$tid-${obj.optString("7", pid)}-$actor" }
    val page = obj.optInt(if (numbered) "10" else "page").takeIf { it > 0 }
    return CommunityItem(
        id = id, title = title.ifBlank { "提醒" }, summary = summary, actor = actor,
        tid = tid, pid = pid, createdAt = at, unread = !obj.optBoolean("localRead"),
        page = page, isPrivateMessage = type == 10 || type == 11
    )
}

internal fun parsePrivateMessagePage(data: JSONObject): PrivateMessagePage {
    val users = data.optJSONObject("userInfo")
    val rows = when (val messages = data.opt("allmsgs")) {
        is JSONObject -> messages.keys().asSequence().mapNotNull(messages::optJSONObject)
        is JSONArray -> (0 until messages.length()).asSequence().mapNotNull(messages::optJSONObject)
        else -> emptySequence()
    }
    val items = rows.mapNotNull { row ->
        val id = row.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val content = row.optString("content").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val authorId = row.optString("from")
        CommunityItem(
            id = id,
            title = stripTags(row.optString("subject")),
            summary = stripTags(content),
            actor = users?.optJSONObject(authorId)?.optString("username").orEmpty().ifBlank { authorId },
            createdAt = row.optLong("time")
        )
    }.distinctBy { it.id }.sortedBy { it.createdAt }.toList()
    val next = data.optString("nextPage")
    return PrivateMessagePage(items, next.isNotBlank() && next != "0")
}
