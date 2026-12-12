package com.qingyi5427.ngaqing.ui

import android.net.Uri
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.model.Board

object Routes {
    const val LOGIN = "login"
    const val ADD_ACCOUNT = "login/add-account"
    const val DISCOVER = "discover"
    const val BOARDS = "boards"
    const val THREADS = "threads/{fid}/{name}?stid={stid}"
    const val POSTS = "posts/{tid}?pid={pid}&notificationPage={notificationPage}&draftKind={draftKind}&draftPid={draftPid}&fid={fid}&stid={stid}&name={name}"
    const val FAVORITES = "favorites"
    const val PROFILE = "profile"
    const val DRAFTS = "drafts"
    const val SETTINGS = "settings"
    const val HISTORY = "history"
    const val SEARCH = "search?fid={fid}&stid={stid}&name={name}&query={query}"
    const val NEW_TOPIC = "new-topic/{fid}/{name}?stid={stid}"
    const val COMMUNITY = "community"
    const val USER = "user/{uid}/{name}"
    const val WEB_EDITOR = "web-editor?url={url}&title={title}"

    fun threadRoute(fid: String, name: String, stid: String? = null): String =
        "threads/$fid/${Uri.encode(name)}" + if (stid.isNullOrBlank()) "" else "?stid=${Uri.encode(stid)}"

    fun postRoute(tid: String, pid: String? = null, notificationPage: Int? = null): String = buildString {
        append("posts/${Uri.encode(tid)}")
        val params = buildList {
            if (!pid.isNullOrBlank()) add("pid=${Uri.encode(pid)}")
            if (notificationPage != null && notificationPage > 0) add("notificationPage=$notificationPage")
        }
        if (params.isNotEmpty()) append("?").append(params.joinToString("&"))
    }

    /** A direct discovery visit can supply a future split pane without a hidden list on Back. */
    internal fun discussionRoute(tid: String, board: Board?): String {
        val post = postRoute(tid)
        if (board == null) return post
        val collection = board.stid?.takeIf { it.isNotBlank() }?.let { "&stid=${Uri.encode(it)}" }.orEmpty()
        return "$post?fid=${Uri.encode(board.fid)}&name=${Uri.encode(board.name)}$collection"
    }

    internal fun draftRoute(draft: DraftEntity): String = if (draft.kind == "new") {
        newTopicRoute(draft.fid, "版块 ${draft.fid}", draft.stid)
    } else {
        val kind = if (draft.targetPid.isBlank()) "topic" else draft.kind
        "${postRoute(draft.tid)}?draftKind=${Uri.encode(kind)}&draftPid=${Uri.encode(draft.targetPid)}"
    }

    fun searchRoute(fid: String?, stid: String? = null, name: String? = null, query: String? = null): String = buildString {
        append("search")
        val params = buildList {
            if (!fid.isNullOrBlank()) add("fid=${Uri.encode(fid)}")
            if (!stid.isNullOrBlank()) add("stid=${Uri.encode(stid)}")
            if (!name.isNullOrBlank()) add("name=${Uri.encode(name)}")
            if (!query.isNullOrBlank()) add("query=${Uri.encode(query)}")
        }
        if (params.isNotEmpty()) append("?").append(params.joinToString("&"))
    }

    fun newTopicRoute(fid: String, name: String, stid: String? = null): String =
        "new-topic/$fid/${Uri.encode(name)}" +
            if (stid.isNullOrBlank()) "" else "?stid=${Uri.encode(stid)}"

    fun userRoute(uid: String, name: String): String = "user/${Uri.encode(uid)}/${Uri.encode(name)}"

    fun webEditorRoute(url: String, title: String): String =
        "web-editor?url=${Uri.encode(url)}&title=${Uri.encode(title)}"

    fun webNewTopicRoute(domain: String, fid: String, stid: String? = null): String =
        webEditorRoute(
            "https://$domain/post.php?action=new&fid=${Uri.encode(fid)}" +
                if (stid.isNullOrBlank()) "" else "&stid=${Uri.encode(stid)}",
            "高级发帖"
        )

    fun webReplyRoute(domain: String, fid: String, tid: String, pid: String? = null, quote: Boolean = false): String =
        webEditorRoute(
            "https://$domain/post.php?action=${if (quote && !pid.isNullOrBlank()) "quote" else "reply"}" +
                "&fid=${Uri.encode(fid)}&tid=${Uri.encode(tid)}" + if (pid.isNullOrBlank()) "" else "&pid=${Uri.encode(pid)}",
            "高级回复"
        )
}
