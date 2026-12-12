package com.qingyi5427.ngaqing.data.repository

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.qingyi5427.ngaqing.data.local.AppDatabase
import com.qingyi5427.ngaqing.data.local.FavoriteEntity
import com.qingyi5427.ngaqing.data.local.ServerFavoriteFolderEntity
import com.qingyi5427.ngaqing.data.local.ServerFavoriteMembershipEntity
import com.qingyi5427.ngaqing.data.local.FavoriteBoardEntity
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.local.ResponseCacheEntity
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.local.WatchedThreadEntity
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import com.qingyi5427.ngaqing.data.local.replyDraftKey
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.Post
import com.qingyi5427.ngaqing.data.model.PostComment
import com.qingyi5427.ngaqing.data.model.PostPage
import com.qingyi5427.ngaqing.data.model.DEFAULT_POST_PAGE_SIZE
import com.qingyi5427.ngaqing.data.model.LEGACY_POST_PAGE_SIZE
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.ThreadPage
import com.qingyi5427.ngaqing.data.model.CommunityItem
import com.qingyi5427.ngaqing.data.model.PrivateMessagePage
import com.qingyi5427.ngaqing.data.model.UserProfile
import com.qingyi5427.ngaqing.data.remote.NgaApi
import com.qingyi5427.ngaqing.data.remote.SignedFavoriteApi
import com.qingyi5427.ngaqing.data.remote.NgaResourceUrls
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import retrofit2.HttpException
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicLong

/**
 * Normalize the different avatar URL shapes returned by NGA's user dictionary.
 * Older accounts can still point at retired nga.178.com/ngacn.cc image hosts,
 * while some responses omit the scheme (or even the host) entirely.
 */
internal fun normalizeNgaAvatarUrl(raw: String): String {
    // NGA separates extra avatars with `|.a` while sharing the URL prefix.
    // Only the first complete URL is suitable for an image loader.
    val value = raw.trim().replace("&amp;", "&").replace("\\/", "/")
        .substringBefore("|.a").trim()
    if (value.isBlank() || value.equals("null", ignoreCase = true)) return ""

    // Older NGA accounts may return the avatar field as a JSON-like history object
    // instead of a URL. Use the first image URL, matching the official client's logic.
    val candidate = Regex("""https?://[^"\\\s}]+""", RegexOption.IGNORE_CASE)
        .find(value)?.value ?: value

    val absolute = when {
        candidate.startsWith("//") -> "https:$candidate"
        candidate.startsWith("http://", ignoreCase = true) ||
            candidate.startsWith("https://", ignoreCase = true) -> candidate
        Regex("""^img\d*\.(nga\.cn|nga\.178\.com|ngacn\.cc|ngabbs\.com)/""", RegexOption.IGNORE_CASE)
            .containsMatchIn(candidate) -> "https://$candidate"
        candidate.startsWith("/") -> "https://img.nga.cn$candidate"
        else -> "https://img.nga.cn/${candidate.removePrefix("./")}"
    }

    val migrated = absolute.replace(
        Regex("""^https?://img\d*\.(nga\.178\.com|ngacn\.cc|ngabbs\.com)(?=/)""", RegexOption.IGNORE_CASE)
    ) { match ->
        val path = absolute.substring(match.range.last + 1)
        val host = if (path.startsWith("/ngabbs/", ignoreCase = true)) "img4.nga.cn" else "img.nga.cn"
        "https://$host"
    }.replace(
        Regex("""^http://img\d*\.nga\.cn(?=/)""", RegexOption.IGNORE_CASE)
    ) { match -> match.value.replaceFirst("http://", "https://", ignoreCase = true) }

    // An earlier project probe found TLS 567 for an NGA avatar that worked over
    // HTTP. Keep this narrow compatibility rule until a real avatar can be
    // checked again; cleartext is allowed only for these two hosts.
    return migrated.replace(
        Regex("""^https://(img4?\.nga\.cn)(/avatars/)""", RegexOption.IGNORE_CASE)
    ) { match -> "http://${match.groupValues[1]}${match.groupValues[2]}" }
}

/** Resolve relative media URLs hidden inside NGA's legacy [flash] attachment tags. */
internal fun absolutizeNgaMediaTags(content: String, attachmentsPrefix: String): String {
    if (attachmentsPrefix.isBlank()) return content
    return content.replace(
        Regex(
            """(\[flash(?:=(?:video|audio))?\])\s*\./((?:attachments/|mon_\d{6}/)[^\[\r\n]+?)\s*(\[/flash\])""",
            RegexOption.IGNORE_CASE
        )
    ) { match ->
        val relative = if (attachmentsPrefix.endsWith("/attachments/", ignoreCase = true)) {
            match.groupValues[2].removePrefix("attachments/")
        } else {
            match.groupValues[2]
        }
        "${match.groupValues[1]}$attachmentsPrefix$relative${match.groupValues[3]}"
    }
}

internal fun buildBoardGroup(
    categoryName: String,
    groupName: String,
    boards: List<Board>
): BoardGroup {
    val normalizedGroup = normalizeBoardName(groupName)
    val parent = boards.firstOrNull {
        normalizeBoardName(it.name) == normalizedGroup
    }
    return BoardGroup(
        categoryName = categoryName,
        groupName = groupName,
        parent = parent,
        children = if (parent == null) boards else boards.filterNot {
            it.fid == parent.fid && it.stid == parent.stid
        }
    )
}

private fun normalizeBoardName(name: String): String =
    name.trim().removeSurrounding("《", "》").replace(" ", "")

/**
 * Single source of truth for NGA data: network + local cache (favorites).
 * All network responses are GBK-decoded Strings (see [com.qingyi5427.ngaqing.data.remote.GbkConverterFactory]).
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class NgaRepository @Inject constructor(
    private val network: dagger.Lazy<NgaApi>,
    private val prefs: UserPreferences,
    private val db: AppDatabase,
    @ApplicationContext private val context: Context,
    private val signedFavorites: SignedFavoriteApi = SignedFavoriteApi(prefs)
) {
    internal constructor(
        api: NgaApi, prefs: UserPreferences, db: AppDatabase, context: Context,
        signedFavorites: SignedFavoriteApi = SignedFavoriteApi(prefs)
    ) : this(dagger.Lazy { api }, prefs, db, context, signedFavorites)

    private val api: NgaApi get() = network.get()

    /** 缓存持久化不阻塞网络结果交付；同一把锁保证“清空缓存”不会和后台写入交错。 */
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheMutex = Mutex()
    private var lastCachePruneAt = 0L
    private val cacheGeneration = AtomicLong(0L)

    init {
        cacheScope.launch { java.io.File(context.filesDir, "nga_debug_json_error.txt").delete() }
    }

    suspend fun captureSession(): RequestPreferences = prefs.requestPreferences()

    suspend fun isSessionCurrent(snapshot: RequestPreferences): Boolean =
        prefs.requestPreferences().let {
            it.uid == snapshot.uid && it.cid == snapshot.cid && it.revision == snapshot.revision
        }

    private fun ownerOf(uid: String): String = uid.ifBlank { "__guest__" }

    private suspend fun requireCurrent(session: RequestPreferences) {
        if (!isSessionCurrent(session)) throw CancellationException("账号已切换，请在当前账号重新操作")
    }

    private suspend fun requireSession(session: RequestPreferences?): RequestPreferences =
        (session ?: captureSession()).also { requireCurrent(it) }

    // ---------- Board tree (app_api home category) ----------

    // Reuse decoding, never the lookup: Room or the server must still supply the
    // exact bytes. One slot per decoder also coalesces simultaneous equal payloads.
    private class LastDecoded<T>(private val parse: (String) -> T) {
        private class Entry<T>(val uid: String, val revision: Long, val generation: Long,
            val raw: String, val value: T)
        private var last: Entry<T>? = null
        private val lock = Mutex()

        suspend fun decode(session: RequestPreferences, generation: Long, raw: String): T =
            withContext(Dispatchers.Default) {
                lock.withLock {
                    val entry = last
                    if (entry != null && entry.uid == session.uid && entry.revision == session.revision &&
                        entry.generation == generation && entry.raw == raw) {
                        entry.value
                    } else {
                        parse(raw).also { last = Entry(session.uid, session.revision, generation, raw, it) }
                    }
                }
            }
    }

    private val directoryDecoder = LastDecoded(::parseCategory)
    private val discussionDecoder = LastDecoded { raw -> parseThreads(raw) }

    suspend fun cachedCategory(): List<BoardGroup> {
        val session = captureSession()
        val generation = cacheGeneration.get()
        val raw = db.responseCacheDao().get(ownerOf(session.uid), "category")?.payload ?: return emptyList()
        return try {
            val groups = directoryDecoder.decode(session, generation, raw)
            requireCurrent(session)
            if (generation == cacheGeneration.get()) groups else emptyList()
        } catch (_: ResponseFormatException) { emptyList() }
    }

    // Callers already read cachedCategory first. Keep transport failure distinguishable
    // from a fresh directory and avoid decoding the same cached tree twice offline.
    suspend fun fetchCategory(): Result<List<BoardGroup>> = runCatching {
        val session = captureSession()
        val generation = cacheGeneration.get()
        // Retrofit and the TLS client are lazy. Initialize and parse the endpoint
        // on a worker even when discovery is the first consumer in a cold process.
        val raw = withContext(Dispatchers.IO) { api.homeCategory(session = session) }
        requireCurrent(session)
        val parsed = directoryDecoder.decode(session, generation, raw)
        requireCurrent(session)
        if (parsed.isNotEmpty()) cacheResponse(session, "category", raw, generation)
        parsed
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    private fun parseCategory(json: String): List<BoardGroup> {
        val root = parseResponseObject(json, "category")
        val data = root.optJSONObject("data") ?: return emptyList()
        // app_api 仍提供旧版图标表，可作为非数字 fid 的兼容兜底。
        // 常规 fid / 合集 stid 优先使用 NGA 当前稳定的标准图标路径。
        val other = root.optJSONObject("other")
        val iconMap = parseForumIcons(other)
        val iconBase = (other?.optString("forum_icon_pre", "") ?: "")
            .replaceFirst("http://", "https://")   // 图床同时支持 https，统一使用
            .trimEnd('/')
        val groups = mutableListOf<BoardGroup>()
        for (catKey in data.keys()) {
            val cat = data.optJSONObject(catKey) ?: continue
            val categoryName = cat.optString("name", catKey)
            val groupObj = cat.optJSONObject("groups") ?: continue
            for (gKey in groupObj.keys()) {
                val g = groupObj.optJSONObject(gKey) ?: continue
                val groupName = g.optString("name", gKey)
                val forumsObj = g.optJSONObject("forums") ?: continue
                val boards = mutableListOf<Board>()
                for (fKey in forumsObj.keys()) {
                    val f = forumsObj.optJSONObject(fKey) ?: continue
                    val stid = f.optString("stid", "").takeIf { it.isNotBlank() }
                    val fid = f.optString("fid", "")
                    val icon = iconMap[fid]
                    boards.add(
                        Board(
                            fid = fid,
                            name = f.optString("name", ""),
                            info = f.optString("info", ""),
                            groupName = groupName,
                            categoryName = categoryName,
                            stid = stid,
                            iconUrl = NgaResourceUrls.boardIcon(fid, stid)
                                ?: icon?.takeIf { !it.startsWith("-") }
                                    ?.let { if (iconBase.isNotBlank()) "$iconBase/$it.png" else null },
                            iconColor = icon?.takeIf { it.startsWith("-") }?.toIntOrNull()
                        )
                    )
                }
                if (boards.isNotEmpty()) {
                    // category 接口没有显式 parent_fid；母板块会以“与 group 同名的 forum”
                    // 出现在该组中。其余 group 只是不可点击的分类标题。
                    groups.add(buildBoardGroup(categoryName, groupName, boards))
                }
            }
        }
        return groups
    }

    /**
     * 解析 other.forum_icon_list 的字符串分组（f/s/c），返回 fid -> icon 字符串映射。
     * 配对规则：元素为 "?fid" 时，其前一个元素是对应 icon（正数=图片编号，负数=ARGB 颜色）。
     */
    private fun parseForumIcons(other: JSONObject?): Map<String, String> {
        if (other == null) return emptyMap()
        val list = other.optJSONObject("forum_icon_list") ?: return emptyMap()
        val map = mutableMapOf<String, String>()
        for (gk in list.keys()) {
            val v = list.optString(gk, "")
            if (v.isBlank()) continue
            val parts = v.split(",")
            for (i in 1 until parts.size) {
                val p = parts[i].trim()
                if (p.startsWith("?")) {
                    map[p.substring(1)] = parts[i - 1].trim()
                }
            }
        }
        return map
    }

    // ---------- Thread list (thread.php) ----------

    private fun threadCacheKey(
        fid: String, stid: String?, page: Int, authorId: String?, recommendedOnly: Boolean, sortByPostDate: Boolean
    ) = listOf("threads", fid, stid.orEmpty(), page.toString(), authorId.orEmpty(),
        recommendedOnly.toString(), sortByPostDate.toString()).joinToString(":")

    suspend fun cachedDiscussions(board: Board): ThreadPage? = cachedThreads(
        captureSession(), threadCacheKey(board.fid, board.stid, 1, null, false, false)
    )

    private suspend fun cachedThreads(session: RequestPreferences, key: String): ThreadPage? {
        val generation = cacheGeneration.get()
        val cached = db.responseCacheDao().get(ownerOf(session.uid), key) ?: return null
        val parsed = discussionDecoder.decode(session, generation, cached.payload)
        requireCurrent(session)
        if (generation != cacheGeneration.get()) return null
        return parsed.takeIf { it.error == null }?.copy(fromCache = true, cachedAt = cached.updatedAt)
    }

    suspend fun getThreads(
        fid: String,
        stid: String? = null,
        page: Int = 1,
        authorId: String? = null,
        recommendedOnly: Boolean = false,
        sortByPostDate: Boolean = false
    ): ThreadPage {
        val session = captureSession()
        val generation = cacheGeneration.get()
        val cacheKey = threadCacheKey(fid, stid, page, authorId, recommendedOnly, sortByPostDate)
        // NGA 偶发返回被截断的 JSON（响应不完整），解析/传输类失败自动重试
        var last: ThreadPage? = null
        for (attempt in 0 until 3) {
            val r = runCatching {
                val raw = withContext(Dispatchers.IO) {
                    api.threadList(
                        fid = fid.takeUnless { stid != null },
                        stid = stid,
                        page = page,
                        authorId = authorId,
                        recommend = 1.takeIf { recommendedOnly },
                        orderBy = "postdatedesc".takeIf { recommendedOnly || sortByPostDate },
                        user = 1.takeIf { recommendedOnly },
                        session = session
                    )
                }
                if (page == 1 && authorId == null && !recommendedOnly && !sortByPostDate) {
                    discussionDecoder.decode(session, generation, raw)
                } else parseThreadsOffMain(raw)
            }.getOrElse {
                if (it is CancellationException) throw it
                ThreadPage(error = it.message ?: "error", raw = "")
            }
            if (!isSessionCurrent(session)) return ThreadPage(error = "账号已切换", raw = "")
            if (r.error == null) {
                if (r.raw.isNotBlank()) cacheResponse(session, cacheKey, r.raw, generation)
                return r
            }
            last = r
            if (!isRetryableError(r.error)) break
            if (attempt < 2) delay(600L * (attempt + 1))
        }
        if (!isSessionCurrent(session)) return ThreadPage(error = "账号已切换", raw = "")
        return cachedThreads(session, cacheKey) ?: last ?: ThreadPage(error = "加载失败", raw = "")
    }

    private fun parseThreads(raw: String, isXml: Boolean = false): ThreadPage {
        val clean = if (isXml) raw.trimStart() else preprocess(raw)
        return try {
            val root = if (isXml) parseTopicSearchXml(clean) else JSONObject(clean)
            val data = root.optJSONObject("data") ?: root.takeIf { it.has("__T") }
            if (data == null) {
                return ThreadPage(error = errorOf(root))
            }
            val forum = data.optJSONObject("__F")
            val forumName = forum?.optString("name") ?: ""
            val parentFid = forum?.optString("fid", "").orEmpty()
            val subBoards = parseSubBoards(forum?.opt("sub_forums"), parentFid, forumName)
            val total = data.optInt("__ROWS", 0)
            val rawThreads = data.opt("__T")
            if (rawThreads !is JSONObject && rawThreads !is JSONArray && data.optInt("__ROWS", -1) != 0) {
                return ThreadPage(error = errorOf(root))
            }
            // 用户字典 __U: uid -> {username, avatar,...}，用于帖子列表显示真实头像
            val uObj = data.optJSONObject("__U")
            val avatarByUid: Map<String, String> = if (uObj != null) {
                uObj.keys().asSequence().mapNotNull { k ->
                    val u = uObj.optJSONObject(k) ?: return@mapNotNull null
                    val av = normalizeNgaAvatarUrl(u.optString("avatar", ""))
                    if (av.isBlank()) null else k to av
                }.toMap()
            } else emptyMap()
            val threads = mutableListOf<ThreadItem>()
            for (t in indexObjects(rawThreads)) {
                val authorId = t.optString("authorid", "")
                threads.add(
                    ThreadItem(
                        tid = t.optString("tid", ""),
                        subject = stripTags(t.optString("subject", "")),
                        author = t.optString("author", ""),
                        authorId = authorId,
                        postDate = t.optLong("postdate", 0L),
                        lastPostDate = t.optLong("lastpost", t.optLong("postdate", 0L)),
                        replies = t.optInt("replies", 0),
                        lastPoster = t.optString("lastposter", ""),
                        type = t.optString("type", ""),
                        recommend = t.optInt("recommend", 0),
                        forumName = forumName,
                        avatar = avatarByUid[authorId] ?: ""
                    )
                )
            }
            ThreadPage(threads = threads, subBoards = subBoards, totalRows = total,
                raw = if (isXml) root.toString() else clean,
                pageSize = data.optInt("__T__ROWS_PAGE"))
        } catch (e: Exception) {
            logJsonFailure(if (isXml) "topics-xml" else "topics", raw.length, clean.length, e)
            ThreadPage(error = THREAD_FORMAT_ERROR)
        }
    }

    /**
     * NGA 的 sub_forums 同时承载普通子板块和主题合集：
     * 普通 key 使用 fid；以 t 开头的 key 使用 stid。字段 0/1/2 分别为 id、名称、说明。
     */
    private fun parseSubBoards(value: Any?, parentFid: String, forumName: String): List<Board> {
        val obj = when (value) {
            is JSONObject -> value
            is String -> value.takeIf { it.isNotBlank() }?.let {
                runCatching { JSONObject(it) }.getOrNull()
            }
            else -> null
        } ?: return emptyList()

        return obj.keys().asSequence().mapNotNull { key ->
            val item = obj.optJSONObject(key) ?: return@mapNotNull null
            val id = item.optString("0", "").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val isCollection = key.startsWith("t", ignoreCase = true)
            Board(
                fid = if (isCollection) parentFid else id,
                stid = id.takeIf { isCollection },
                name = item.optString("1", "").ifBlank { return@mapNotNull null },
                info = item.optString("2", ""),
                groupName = forumName,
                categoryName = forumName,
                iconUrl = NgaResourceUrls.boardIcon(
                    if (isCollection) parentFid else id,
                    id.takeIf { isCollection }
                )
            )
        }.toList()
    }

    // ---------- Post page (read.php) ----------

    suspend fun locatePostPage(tid: String, pid: String, session: RequestPreferences): Int? {
        return try {
            val response = api.locatePost(pid, session = session)
            response.body()?.close()
            response.errorBody()?.close()
            requireCurrent(session)
            val url = response.raw().request.url
            if (!response.isSuccessful || url.queryParameter("tid") != tid) return null
            url.queryParameter("page")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getPosts(
        tid: String,
        page: Int = 1,
        authorId: String? = null
    ): PostPage {
        val session = captureSession()
        val generation = cacheGeneration.get()
        val cacheKey = "posts:$tid:$page:${authorId.orEmpty()}"
        // NGA 偶发返回被截断的 JSON（响应不完整），解析/传输类失败自动重试
        var last: PostPage? = null
        var xmlAttempt = 0
        for (attempt in 0 until 3) {
            val r = runCatching {
                val raw = if (xmlAttempt == 0) {
                    api.read(tid, page, authorId = authorId, session = session)
                } else {
                    api.readXml(
                        tid, page, authorId, lite = "xml".takeIf { xmlAttempt == 1 },
                        output = 10.takeIf { xmlAttempt == 2 }, uid = session.uid, token = session.cid,
                        session = session
                    )
                }
                parsePostsOffMain(raw, isXml = xmlAttempt != 0)
            }.getOrElse {
                if (it is CancellationException) throw it
                PostPage(error = it.message ?: "error", raw = "")
            }
            if (!isSessionCurrent(session)) return PostPage(error = "账号已切换", raw = "")
            if (r.error == null) {
                if (r.raw.isNotBlank()) cacheResponse(session, cacheKey, r.raw, generation)
                return r
            }
            if (xmlAttempt == 0) {
                last = r
                if (!isRetryableError(r.error)) break
            }
            if (xmlAttempt != 0 || r.error == POST_FORMAT_ERROR) {
                // Compact XML is the upstream client's normal read endpoint.
                xmlAttempt++
            }
            if (attempt < 2) delay(600L * (attempt + 1))
        }
        if (!isSessionCurrent(session)) return PostPage(error = "账号已切换", raw = "")
        return cachedPosts(session, cacheKey)?.copy(cacheReason = last?.error) ?: last ?: PostPage(error = "加载失败", raw = "")
    }

    suspend fun getCachedPosts(tid: String, page: Int, authorId: String?): PostPage =
        cachedPosts(captureSession(), "posts:$tid:$page:${authorId.orEmpty()}")
            ?: PostPage(error = "第 ${page} 页尚未缓存", raw = "")

    private suspend fun cachedPosts(session: RequestPreferences, key: String): PostPage? {
        val cached = db.responseCacheDao().get(ownerOf(session.uid), key) ?: return null
        val parsed = parsePostsOffMain(cached.payload, fallbackPageSize = LEGACY_POST_PAGE_SIZE)
        requireCurrent(session)
        return parsed.takeIf { it.error == null }?.copy(fromCache = true, cachedAt = cached.updatedAt)
    }

    /** 判定错误是否属于「可重试」的解析/传输类失败（NGA 偶发截断响应）。业务错误（帖子不存在等）不重试。 */
    private fun isRetryableError(e: String?): Boolean {
        if (e.isNullOrBlank()) return false
        if (e == THREAD_FORMAT_ERROR || e == POST_FORMAT_ERROR) return true
        val m = e.lowercase()
        return m.contains("json") || m.contains("unterminated") ||
            m.contains("unexpected end") || m.contains("end of input") ||
            m.contains("eof") || m.contains("truncat") ||
            m.contains("timeout") || m.contains("connect") || m.contains("socket")
    }

    private fun parsePosts(raw: String, isXml: Boolean, fallbackPageSize: Int): PostPage {
        val clean = if (isXml) raw.trimStart() else preprocess(raw)
        return try {
            val root = if (isXml) parseReaderXml(clean) else JSONObject(clean)
            val data = root.optJSONObject("data") ?: root.takeIf { it.has("__R") }
            val rows = data?.opt("__R")
            if (data == null || (rows !is JSONObject && rows !is JSONArray)) {
                return PostPage(error = if (root.has("error")) errorOf(root) else POST_FORMAT_ERROR)
            }
            val totalRows = data.optInt("__ROWS", 0)
            val serverPageSize = data.optInt("__R__ROWS_PAGE").takeIf { it > 0 }
            val pageSize = serverPageSize ?: fallbackPageSize
            val thread = data.optJSONObject("__T")
            // Some read responses only specify the board on the enclosing topic.
            val threadFid = thread?.optString("fid", "").orEmpty()
            val fallbackFid = threadFid.trim().takeIf { (it.toLongOrNull() ?: 0L) != 0L }.orEmpty()
            val attachPrefix = resolveAttachPrefix(data)
            // 用户字典 __U: uid -> {username, avatar,...}，用于评论作者名 / 引用 @用户名 / 帖子头像
            val uObj = data.optJSONObject("__U")
            val nameByUid: Map<String, String> = if (uObj != null) {
                uObj.keys().asSequence().mapNotNull { k ->
                    val u = uObj.optJSONObject(k) ?: return@mapNotNull null
                    val nm = u.optString("username", "")
                    if (nm.isBlank()) null else k to nm
                }.toMap()
            } else emptyMap()
            val avatarByUid: Map<String, String> = if (uObj != null) {
                uObj.keys().asSequence().mapNotNull { k ->
                    val u = uObj.optJSONObject(k) ?: return@mapNotNull null
                    val av = normalizeNgaAvatarUrl(u.optString("avatar", ""))
                    if (av.isBlank()) null else k to av
                }.toMap()
            } else emptyMap()
            val posts = mutableListOf<Post>()
            for ((i, r) in indexObjects(rows).withIndex()) {
                val content = r.optString("content", r.optString("subject", ""))
                val authorId = r.optString("authorid", "")
                posts.add(
                    Post(
                        tid = r.optString("tid", ""),
                        pid = r.optString("pid", ""),
                        author = r.optString("author", "").ifBlank { nameByUid[authorId] ?: authorId },
                        authorId = authorId,
                        subject = r.optString("subject", ""),
                        postDate = r.optLong("postdatetimestamp").takeIf { it > 0 }
                            ?: parsePostDate(r.optString("postdate", "")),
                        lou = r.optInt("lou", i + 1),
                        content = rewriteImages(content, attachPrefix),
                        signature = rewriteImages(r.optString("signature", ""), attachPrefix),
                        comments = parseComments(r.optJSONObject("comment"), attachPrefix, nameByUid),
                        avatar = avatarByUid[r.optString("authorid", "")] ?: "",
                        fid = r.optString("fid", "").ifBlank { fallbackFid }
                    )
                )
            }
            if (serverPageSize == null) data.put("__R__ROWS_PAGE", pageSize)
            PostPage(
                posts = posts,
                subject = stripTags(thread?.optString("subject", "").orEmpty()),
                author = thread?.optString("author", "").orEmpty(),
                authorId = thread?.optString("authorid", "").orEmpty(),
                fid = threadFid,
                totalRows = totalRows,
                raw = if (isXml || serverPageSize == null) root.toString() else clean,
                users = nameByUid,
                pageSize = pageSize
            )
        } catch (e: Exception) {
            logJsonFailure(if (isXml) "posts-xml" else "posts", raw.length, clean.length, e)
            PostPage(error = POST_FORMAT_ERROR)
        }
    }

    private fun parseComments(commObj: JSONObject?, attachPrefix: String, nameByUid: Map<String, String>): List<PostComment> {
        if (commObj == null) return emptyList()
        val out = mutableListOf<PostComment>()
        val keys = commObj.keys().asSequence().toList()
        for (k in keys) {
            val c = commObj.optJSONObject(k) ?: continue
            val uid = c.optString("authorid", "")
            val author = c.optString("author", "").ifBlank { nameByUid[uid] ?: uid }
            out.add(
                PostComment(
                    author = author,
                    content = rewriteImages(c.optString("content", ""), attachPrefix),
                    postDate = parsePostDate(c.optString("postdate", ""))
                )
            )
        }
        return out
    }

    // ---------- Search ----------

    suspend fun search(key: String, fid: String? = null, stid: String? = null): ThreadPage =
        search(key, fid, stid, page = 1)

    suspend fun search(key: String, fid: String?, stid: String?, page: Int): ThreadPage {
        val session = captureSession()
        val generation = cacheGeneration.get()
        val baseKey = "search:${key.trim()}:${fid.orEmpty()}:${stid.orEmpty()}"
        val cacheKey = if (page == 1) baseKey else "search-page:$page:$baseKey"
        return runCatching {
            val raw = api.searchTopics(
                key, fid = fid.takeUnless { stid != null }, stid = stid, page = page,
                searchContent = 1.takeIf { fid == null && stid == null },
                uid = session.uid, token = session.cid, session = session
            )
            requireCurrent(session)
            val parsed = withContext(Dispatchers.Default) { parseThreads(raw, isXml = true) }
            check(parsed.error == null) { parsed.error.orEmpty() }
            if (parsed.raw.isNotBlank()) cacheResponse(session, cacheKey, parsed.raw, generation)
            parsed
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            if (!isSessionCurrent(session)) return ThreadPage(error = "账号已切换", raw = "")
            val cached = db.responseCacheDao().get(ownerOf(session.uid), cacheKey)
            cached?.let {
                parseThreadsOffMain(it.payload).also { requireCurrent(session) }
                    .copy(fromCache = true, cachedAt = it.updatedAt)
            }
                ?: ThreadPage(error = when {
                    fid == null && stid == null && error is HttpException && error.code() == 410 ->
                        "NGA 的全站主题搜索当前不可用，可在匹配版块中搜索。"
                    else -> error.message ?: "搜索失败"
                })
        }
    }

    // ---------- Reply (post.php) ----------

    /**
     * 发表回复。返回 Result 成功消息或错误信息。
     * 响应形如 {"data":{"0":0,"1":"回复成功"}} 或 {"error":{"0":"1:xxx"}}。
     */
    suspend fun reply(fid: String, tid: String, content: String): Result<String> = runCatching {
        val session = captureSession()
        requireCurrent(session)
        val raw = api.reply(fid = fid, tid = tid, content = content, session = session)
        requireCurrent(session)
        parseExplicitPublishSuccess(preprocess(raw), "reply")
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    suspend fun publish(
        action: String,
        fid: String,
        tid: String? = null,
        pid: String? = null,
        stid: String? = null,
        subject: String = "",
        content: String,
        session: RequestPreferences? = null
    ): Result<String> = runCatching {
        require(action in setOf("new", "reply", "quote")) { "不支持的发布动作" }
        val snapshot = requireSession(session)
        val raw = api.publish(
            action = action,
            fid = fid,
            stid = stid,
            tid = tid,
            pid = pid,
            subject = subject,
            content = content,
            session = snapshot
        )
        requireCurrent(snapshot)
        withContext(Dispatchers.Default) {
            parsePublishResult(raw, action)
        }
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    private fun parsePublishResult(raw: String, action: String): String =
        parseExplicitPublishSuccess(preprocess(raw), action)

    // ---------- Shared helpers ----------

    private fun cacheResponse(session: RequestPreferences, key: String, payload: String, generation: Long) {
        cacheScope.launch {
            runCatching {
                cacheMutex.withLock {
                    if (generation != cacheGeneration.get()) return@withLock
                    if (!isSessionCurrent(session)) return@withLock
                    val owner = ownerOf(session.uid)
                    db.responseCacheDao().put(ResponseCacheEntity(key, payload, ownerUid = owner))
                    val now = System.currentTimeMillis()
                    if (now - lastCachePruneAt >= CACHE_PRUNE_INTERVAL_MILLIS) {
                        db.responseCacheDao().pruneTransient(now - CACHE_RETENTION_MILLIS)
                        lastCachePruneAt = now
                    }
                }
            }.onFailure { error ->
                Log.w("NgaCache", "后台缓存写入失败: ${error.javaClass.simpleName}")
            }
        }
    }

    suspend fun cacheUsage(uid: String): Map<String, Long> {
        val owner = ownerOf(uid)
        val usage = db.responseCacheDao().usage(owner)
        return mapOf("主题正文" to usage.posts,
            "浏览历史" to db.historyDao().count(owner).toLong(),
            "消息提醒" to usage.notifications,
            "列表与搜索" to usage.total - usage.posts - usage.notifications,
            "响应数据" to usage.bytes)
    }

    suspend fun clearGroup(uid: String, kind: String) {
        val session = captureSession()
        require(session.uid == uid)
        cacheGeneration.incrementAndGet()
        cacheMutex.withLock {
            requireCurrent(session)
            val owner = ownerOf(uid)
            when (kind) {
                "浏览历史" -> db.historyDao().clear(owner)
                "消息提醒" -> db.responseCacheDao().clearGroup(owner, "notification:%")
                "主题正文" -> db.responseCacheDao().clearGroup(owner, "posts:%")
                "列表与搜索" -> db.responseCacheDao().clearTransient(owner)
            }
        }
    }

    suspend fun clearResponseCache() = withContext(Dispatchers.IO) {
        val session = captureSession()
        cacheGeneration.incrementAndGet()
        cacheMutex.withLock {
            requireCurrent(session)
            db.responseCacheDao().clear(ownerOf(session.uid))
        }
    }

    // ---------- Drafts ----------

    suspend fun draft(key: String, session: RequestPreferences? = null): DraftEntity? {
        val snapshot = requireSession(session)
        return db.draftDao().get(ownerOf(snapshot.uid), key)
    }

    internal suspend fun replyDraft(tid: String, key: String, session: RequestPreferences): DraftEntity? =
        db.withTransaction {
            requireCurrent(session)
            val owner = ownerOf(session.uid)
            val dao = db.draftDao()
            val legacy = dao.get(owner, "reply:$tid")
            if (legacy != null) {
                val destination = replyDraftKey(tid, legacy.targetPid, legacy.kind == "quote")
                val scoped = dao.get(owner, destination)
                if (legacy.content.isNotBlank() && (scoped == null || legacy.updatedAt > scoped.updatedAt)) {
                    dao.put(legacy.copy(key = destination))
                }
                dao.delete(owner, legacy.key)
            }
            dao.get(owner, key).also { requireCurrent(session) }
        }

    internal fun hasDrafts(uid: String) = db.draftDao().hasDrafts(ownerOf(uid))

    internal fun drafts(uid: String): Flow<List<DraftEntity>> = db.draftDao().all(ownerOf(uid))

    suspend fun saveDraft(item: DraftEntity, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        db.draftDao().put(item.copy(ownerUid = ownerOf(snapshot.uid)))
    }

    suspend fun deleteDraft(key: String, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        db.draftDao().delete(ownerOf(snapshot.uid), key)
    }

    // ---------- Watched threads ----------

    fun watchedThreads(): Flow<List<WatchedThreadEntity>> = prefs.uid.flatMapLatest {
        db.watchedThreadDao().all(ownerOf(it))
    }

    suspend fun isWatching(tid: String, session: RequestPreferences? = null): Boolean =
        db.watchedThreadDao().get(ownerOf(requireSession(session).uid), tid) != null

    suspend fun watchThread(
        tid: String, title: String, fid: String, replies: Int,
        session: RequestPreferences? = null
    ) {
        val snapshot = requireSession(session)
        db.watchedThreadDao().put(
            WatchedThreadEntity(
                tid = tid,
                title = title,
                fid = fid,
                lastKnownReplies = replies,
                lastSeenReplies = replies,
                ownerUid = ownerOf(snapshot.uid)
            )
        )
    }

    suspend fun unwatchThread(tid: String, session: RequestPreferences? = null) =
        db.watchedThreadDao().delete(ownerOf(requireSession(session).uid), tid)

    // ---------- Community / user ----------

    suspend fun notifications(since: Long = 0): Result<List<CommunityItem>> = runCatching {
        val session = captureSession()
        val owner = ownerOf(session.uid)
        val dao = db.responseCacheDao()
        val generation = cacheGeneration.get()
        try {
            val raw = api.notifications(since = since, session = session)
            val rows = withContext(Dispatchers.Default) {
                val root = parseResponseObject(raw, "notifications")
                check(!root.has("error") && root.has("data")) { "无法读取 NGA 提醒" }
                collectObjects(root.opt("data")).mapNotNull { obj ->
                    notificationItem(obj)?.let { ResponseCacheEntity("notification:${it.id}", obj.toString(), ownerUid = owner) }
                }
            }
            cacheMutex.withLock {
                requireCurrent(session)
                if (generation == cacheGeneration.get()) dao.insertNew(rows)
            }
        } catch (e: java.io.IOException) {
            if (dao.count(owner, "notification:%") == 0) throw e
        }
        val rows = dao.notifications(owner)
        val items = withContext(Dispatchers.Default) {
            rows.mapNotNull { row ->
                try {
                    notificationItem(JSONObject(row.payload))
                } catch (_: JSONException) {
                    null // A malformed old record must not hide the rest of the inbox.
                }
            }.sortedByDescending { it.createdAt }
        }
        requireCurrent(session)
        items
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    suspend fun markNotificationRead(id: String, session: RequestPreferences) {
        cacheMutex.withLock {
            requireCurrent(session)
            val dao = db.responseCacheDao()
            val row = dao.get(ownerOf(session.uid), "notification:$id") ?: return
            dao.put(row.copy(payload = JSONObject(row.payload).put("localRead", true).toString()))
        }
    }

    suspend fun privateMessages(page: Int = 1): Result<List<CommunityItem>> = runCatching {
        val session = captureSession()
        val raw = api.messages(page = page, session = session)
        requireCurrent(session)
        withContext(Dispatchers.Default) { parseCommunityItems(raw, "私信") }
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    suspend fun privateMessage(id: String, page: Int): Result<PrivateMessagePage> = runCatching {
        val session = captureSession()
        val raw = api.messages(action = "read", page = page, messageId = id, session = session)
        requireCurrent(session)
        withContext(Dispatchers.Default) {
            val root = parseResponseObject(raw, "private-message")
            val data = root.optJSONObject("data")?.optJSONObject("0") ?: error(errorOf(root))
            parsePrivateMessagePage(data)
        }.also { requireCurrent(session) }
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    suspend fun userProfile(
        uid: String,
        session: RequestPreferences? = null
    ): Result<UserProfile> = runCatching {
        val requestSession = requireSession(session)
        val raw = api.userInfo(uid = uid, session = requestSession)
        requireCurrent(requestSession)
        withContext(Dispatchers.Default) {
            val root = parseResponseObject(raw, "user")
            val data = root.optJSONObject("data") ?: throw IllegalStateException(errorOf(root))
            val item = data.optJSONObject("0") ?: data
            UserProfile(
                uid = item.optString("uid", uid),
                username = item.optString("username", uid),
                avatar = normalizeNgaAvatarUrl(item.optString("avatar", "")),
                group = item.optString("group", ""),
                title = item.optString("title", ""),
                signature = item.optString("sign", ""),
                posts = item.optInt("posts", 0),
                reputation = item.optInt("rvrc", 0),
                followedBy = item.optInt("follow_by_num", 0),
                lastVisit = item.optLong("lastvisit", 0L)
            )
        }
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    suspend fun userTopics(uid: String, page: Int = 1): Result<List<ThreadItem>> = runCatching {
        val session = captureSession()
        val raw = api.userTopics(uid = uid, page = page, session = session)
        requireCurrent(session)
        withContext(Dispatchers.Default) {
            val root = parseResponseObject(raw, "user-replies")
            val data = root.optJSONObject("data") ?: throw IllegalStateException(errorOf(root))
            val items = mutableListOf<ThreadItem>()
            collectObjects(data).forEach { item ->
                val tid = item.optString("tid", "")
                val subject = stripTags(item.optString("subject", item.optString("title", "")))
                if (tid.isNotBlank() && subject.isNotBlank()) {
                    items += ThreadItem(
                        tid = tid,
                        subject = subject,
                        author = item.optString("author", item.optString("username", "")),
                        authorId = item.optString("authorid", uid),
                        postDate = item.optLong("postdate", item.optLong("time", 0L)),
                        lastPostDate = item.optLong("lastpost", item.optLong("postdate", 0L)),
                        replies = item.optInt("replies", 0),
                        forumName = item.optString("fname", item.optString("forum", ""))
                    )
                }
            }
            items.distinctBy { it.tid }
        }
    }.also { it.exceptionOrNull()?.let { error -> if (error is CancellationException) throw error } }

    private suspend fun parseThreadsOffMain(raw: String): ThreadPage =
        withContext(Dispatchers.Default) { parseThreads(raw) }

    private suspend fun parsePostsOffMain(
        raw: String,
        isXml: Boolean = false,
        fallbackPageSize: Int = DEFAULT_POST_PAGE_SIZE
    ): PostPage = withContext(Dispatchers.Default) { parsePosts(raw, isXml, fallbackPageSize) }

    private fun parseCommunityItems(raw: String, fallbackTitle: String): List<CommunityItem> {
        val root = parseResponseObject(raw, "private-message-list")
        val error = root.optJSONObject("error")
        if (error != null) throw IllegalStateException(errorOf(root))
        val data = root.optJSONObject("data") ?: return emptyList()
        return collectObjects(data).mapIndexedNotNull { index, item ->
            val tid = item.optString("tid", item.optString("topic_id", ""))
            val pid = item.optString("pid", item.optString("post_id", ""))
            val title = stripTags(
                item.optString("subject", item.optString("title", item.optString("type", "")))
            ).ifBlank { fallbackTitle }
            val summary = stripTags(
                item.optString("content", item.optString("message", item.optString("msg", "")))
            )
            val actor = item.optString(
                "from_username",
                item.optString("username", item.optString("author", item.optString("from", "")))
            )
            if (title == fallbackTitle && summary.isBlank() && actor.isBlank() && tid.isBlank()) {
                return@mapIndexedNotNull null
            }
            CommunityItem(
                id = item.optString("mid", item.optString("id", "$fallbackTitle-$index-${tid}-${pid}")),
                title = title,
                summary = summary,
                actor = actor,
                tid = tid,
                pid = pid,
                createdAt = item.optLong("last_modify", item.optLong("time", item.optLong("postdate"))),
                unread = item.optInt("read", item.optInt("is_read", 0)) == 0,
                isPrivateMessage = item.has("mid")
            )
        }.distinctBy { it.id }
    }

    private fun collectObjects(value: Any?): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        fun visit(current: Any?) {
            when (current) {
                is JSONObject -> {
                    val hasIdentity = current.has("tid") || current.has("mid") || current.has("subject") ||
                        current.has("content") || current.has("username") || current.has("author")
                    if (hasIdentity || (current.has("9") && current.has("6"))) out += current
                    current.keys().asSequence().forEach { visit(current.opt(it)) }
                }
                is JSONArray -> for (i in 0 until current.length()) visit(current.opt(i))
            }
        }
        visit(value)
        return out
    }

    private fun resolveAttachPrefix(data: JSONObject): String {
        val g = data.optJSONObject("__GLOBAL") ?: return FALLBACK_ATTACH_PREFIX
        val v = g.optString("_ATTACH_BASE_VIEW", "").trim()
        val base = if (v.isNotBlank()) v else FALLBACK_ATTACH_PREFIX
        // 接口返回的 _ATTACH_BASE_VIEW 常是裸主机（如 "img.nga.cn/attachments/"），
        // 缺协议头会被 WebView 当成相对路径拼到 base URL，导致图片被 ORB 拦截。统一补成 https://。
        val withScheme = when {
            base.startsWith("//") -> "https:$base"
            base.startsWith("http") -> base
            else -> "https://$base"
        }
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }

    companion object {
        // NGA 当前可用图床根（2026-08 CDN 迁移后）。当接口未返回 _ATTACH_BASE_VIEW 时使用。
        private const val FALLBACK_ATTACH_PREFIX = "https://img.nga.cn/attachments/"
        private const val CACHE_RETENTION_MILLIS = 14L * 24 * 60 * 60 * 1000
        private const val CACHE_PRUNE_INTERVAL_MILLIS = 24L * 60 * 60 * 1000
        private const val POST_FORMAT_ERROR = "NGA 返回的主题正文格式无法读取"
        private const val THREAD_FORMAT_ERROR = "NGA 返回的主题列表格式无法读取"
    }

    private fun rewriteImages(html: String, attachPrefix: String): String {
        // 1) 把已失效的旧图床主机重写为当前可用主机。
        var s = NgaResourceUrls.normalizeLegacyImageHosts(html)
        // 2.5) 补齐缺失协议头的图床地址：NGA 接口常在 src/href 里直接返回裸主机
        //      img.nga.cn/attachments/...（无 https://），WebView 会把它当成相对路径
        //      拼到 base URL，结果变成 https://bbs.nga.cn/img.nga.cn/... 被 ORB 拦截。
        //      这里统一补成 https:// 绝对地址。（此格式不以 ./ 或 attachments/ 开头，
        //      因此下面基于前缀的替换规则匹配不到，必须单独处理。）
        s = ensureImageScheme(s)
        // 2) 把相对附件路径补全为绝对地址
        val prefix = NgaResourceUrls.normalizeLegacyImageHosts(attachPrefix).let { p ->
            if (p.isNotBlank() && !p.endsWith("/")) "$p/" else p
        }
        if (prefix.isNotBlank()) {
            // 相对附件：覆盖 src="./mon_YYYYMM/..."、src="mon_YYYYMM/..."、src="./attachments/" 等。
            // 注意：必须匹配完整的 src 值（到引号结束），否则只吃到第一个 '/' 会把后续路径甩到引号外。
            s = s.replace(Regex("""src=["']((?:\./)?(?:attachments|mon_\d{6})/[^"']+)["']""")) { m ->
                val rel = m.groupValues[1].removePrefix("./")
                "src=\"$prefix$rel\""
            }
            // [img]./attachments/...[/img] 或 [img]./mon_...[/img] 也要补全前缀
            s = s.replace(Regex("""\[img[^\]]*\]\./?(attachments/|mon_\d{6}/)([^\]]*)\[/img]""", RegexOption.IGNORE_CASE)) { m ->
                "[img]$prefix${m.groupValues[1]}${m.groupValues[2]}[/img]"
            }
            // NGA 仍使用历史 [flash] 标签承载 MP4/音频附件。先在数据层把相对附件
            // 地址补全，正文解析器才能把它渲染为可点击的媒体卡片。
            s = absolutizeNgaMediaTags(s, prefix)
        }
        // 3) NGA 的 GIF 缩略图路径是 xxx.gif.thumb_ss.jpg，直接请求会 404；还原成 xxx.gif
        s = s.replace(Regex("""(https?://\S+\.gif)\.(thumb_s|medium|thumb|thumb_ss)\.jpg""", RegexOption.IGNORE_CASE), "$1")
        // 4) 静态图缩略图链接（href 里的）还原原图尺寸
        s = s.replace(
            Regex("""(href=["']https?://\S+\.(?:png|jpg|jpeg|webp))\.(thumb_s|medium|thumb|thumb_ss)\.jpg["']""", RegexOption.IGNORE_CASE),
            "$1"
        )
        return s
    }

    /**
     * 把缺少协议头的图床地址补全为 https:// 绝对地址。
     * 例如 src="img.nga.cn/attachments/..." -> src="https://img.nga.cn/attachments/..."。
     * 仅作用于 img*.nga.cn / img*.nga.178.com / img*.ngacn.cc 这些图床主机，不影响主站域名。
     * 已带 http(s):// 的地址不会被重复处理。
     */
    private fun ensureImageScheme(text: String): String {
        // 属性形式：src="img..."  /  href="img..."
        var s = text.replace(
            Regex("""(src|href)=["']img(\d*)\.(nga\.178\.com|ngacn\.cc|nga\.cn)(/[^"']*)["']""", RegexOption.IGNORE_CASE)
        ) { m ->
            val attr = m.groupValues[1]
            val num = m.groupValues[2]
            val rest = m.groupValues[4]
            """$attr="https://img$num.nga.cn$rest""""
        }
        // [img] 形式：内部为裸主机时同样补全
        s = s.replace(
            Regex("""(\[img[^\]]*\])(https?://)?img(\d*)\.(nga\.178\.com|ngacn\.cc|nga\.cn)(/[^\]]*)(\[/img])""", RegexOption.IGNORE_CASE)
        ) { m ->
            val open = m.groupValues[1]
            val scheme = m.groupValues[2]
            val num = m.groupValues[3]
            val rest = m.groupValues[5]
            val close = m.groupValues[6]
            "$open${scheme ?: "https://"}img$num.nga.cn$rest$close"
        }
        return s
    }

    private fun parsePostDate(s: String): Long {
        if (s.isBlank()) return 0L
        // formats seen: "yyyy-MM-dd HH:mm", "yyyy-M-d H:m"
        val fmts = listOf("yyyy-MM-dd HH:mm", "yyyy-M-d H:mm", "yyyy-MM-dd HH:mm:ss")
        for (f in fmts) {
            try {
                val sdf = java.text.SimpleDateFormat(f, java.util.Locale.US)
                sdf.timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
                return sdf.parse(s)?.time ?: 0L
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun preprocess(js: String): String {
        var s = js.trimStart { it.isWhitespace() || it == '\uFEFF' }
        val prefix = "window.script_muti_get_var_store="
        val marker = "/*\$js\$*/"
        s = s.removePrefix(marker).trimStart()
        s = s.removePrefix(prefix).trimStart()
        s = s.removePrefix(marker).trimStart()
        // NGA 返回的是 JS 对象字面量，里面偶尔会出现无引号的特殊数字：
        //   +123（JSON 不支持前导 +）、01234（JSON 不支持前导 0）。
        // 必须用 [{,] / [,}] 做字段边界，防止在普通字符串内容里误替换导致 JSON 串被截断
        // （之前因此出现过 "Unterminated string at character 6109"）。
        s = s.replace(Regex("""([{,]\s*)"content"\s*:\s*\+(\d+)(\s*[,}])""")) { m ->
            "${m.groupValues[1]}\"content\":\"+${m.groupValues[2]}\"${m.groupValues[3]}"
        }
        s = s.replace(Regex("""([{,]\s*)"subject"\s*:\s*\+(\d+)(\s*[,}])""")) { m ->
            "${m.groupValues[1]}\"subject\":\"+${m.groupValues[2]}\"${m.groupValues[3]}"
        }
        s = s.replace(Regex("""([{,]\s*)"content"\s*:\s*(0\d+)(\s*[,}])""")) { m ->
            "${m.groupValues[1]}\"content\":\"${m.groupValues[2]}\"${m.groupValues[3]}"
        }
        s = s.replace(Regex("""([{,]\s*)"subject"\s*:\s*(0\d+)(\s*[,}])""")) { m ->
            "${m.groupValues[1]}\"subject\":\"${m.groupValues[2]}\"${m.groupValues[3]}"
        }
        s = s.replace(Regex("""([{,]\s*)"author"\s*:\s*(0\d+)(\s*[,}])""")) { m ->
            "${m.groupValues[1]}\"author\":\"${m.groupValues[2]}\"${m.groupValues[3]}"
        }
        return s
    }

    private fun logJsonFailure(section: String, size: Int, normalizedSize: Int, error: Exception) {
        // Android's JSONException message can include the entire source.
        val prefix = error.message.orEmpty().take(160)
        val offset = Regex("""\bat character (\d+)""").find(prefix)?.groupValues?.getOrNull(1)
            ?.toIntOrNull()?.takeIf { it in 0..normalizedSize }
        Log.w("NgaJson", "section=$section type=${error.javaClass.simpleName} chars=$size normalized=$normalizedSize offset=$offset")
    }

    private fun parseResponseObject(raw: String, section: String): JSONObject {
        val normalized = preprocess(raw)
        return try {
            JSONObject(normalized)
        } catch (error: JSONException) {
            logJsonFailure(section, raw.length, normalized.length, error)
            throw ResponseFormatException()
        }
    }

    private class ResponseFormatException : IllegalArgumentException("NGA 返回的内容暂时无法读取")

    private fun indexObjects(value: Any?): Sequence<JSONObject> = when (value) {
        is JSONObject -> value.keys().asSequence().mapNotNull(value::optJSONObject)
        is JSONArray -> (0 until value.length()).asSequence().mapNotNull(value::optJSONObject)
        else -> emptySequence()
    }

    private fun errorOf(root: JSONObject): String {
        val err = root.optJSONObject("error")
        if (err != null) {
            // error is object keyed by index -> "15:访客不能直接访问"
            val sb = StringBuilder()
            val keys = err.keys().asSequence().toList()
            for (k in keys) {
                (err.opt(k) as? String)?.let { sb.append(it.take(120)).append(" ") }
            }
            if (sb.isNotBlank()) return sb.toString().trim()
        }
        return "NGA 返回的内容暂时无法读取"
    }

    // ---------- Favorites (Room) ----------

    fun favorites(): Flow<List<FavoriteEntity>> = prefs.uid.flatMapLatest {
        db.favoriteDao().all(ownerOf(it))
    }

    suspend fun isFavorite(tid: String, session: RequestPreferences? = null): Boolean {
        val snapshot = requireSession(session)
        return db.favoriteDao().get(ownerOf(snapshot.uid), tid) != null
    }

    /** A complete cloud snapshot is required before presenting membership choices. */
    suspend fun loadServerFavoriteSelection(
        tid: String, session: RequestPreferences? = null
    ): Result<ServerFavoriteSelection> = try {
        val snapshot = requireSession(session)
        require(snapshot.uid.isNotBlank()) { "请先登录 NGA 再选择云收藏文件夹" }
        val (folders, byFolder) = fetchServerFavoriteSnapshot(snapshot)
        val owner = ownerOf(snapshot.uid)
        requireCurrent(snapshot)
        val selected = byFolder.filterValues { threads -> threads.any { it.tid == tid } }
            .keys.mapTo(mutableSetOf()) { it.id }
        val local = db.favoriteDao().get(owner, tid)?.source == "local"
        Result.success(ServerFavoriteSelection(folders, selected, local))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun signedFavoriteTidSet(
        session: RequestPreferences, folder: String
    ): Set<String> {
        val ids = mutableSetOf<String>()
        var received = 0
        for (page in 1..1000) {
            val root = signedFavorites.listTopics(session, folder, page)
            val items = root.optJSONObject("result")?.optJSONArray("data")
                ?: error("签名收藏列表缺少主题数组")
            val pages = root.optString("totalPage").toIntOrNull()
                ?: error("签名收藏列表缺少页数")
            val total = root.optString("total").toIntOrNull()
                ?: error("签名收藏列表缺少总数")
            check(pages in 0..1000 && (page <= pages || (page == 1 && pages == 0 && total == 0))) {
                "签名收藏分页异常"
            }
            received += items.length()
            (0 until items.length()).forEach { index ->
                val tid = items.optJSONObject(index)?.optString("tid").orEmpty()
                check(tid.isNotBlank() && ids.add(tid)) { "签名收藏主题 ID 缺失或重复" }
            }
            if (page == pages || pages == 0) {
                check(received == total) { "签名收藏列表不完整" }
                return ids
            }
        }
        error("签名收藏页数超过限制")
    }

    suspend fun addLocalFavorite(
        tid: String, title: String, fid: String = "", author: String = "",
        session: RequestPreferences? = null
    ) {
        val snapshot = requireSession(session)
        val owner = ownerOf(snapshot.uid)
        db.withTransaction {
            requireCurrent(snapshot)
            val existing = db.favoriteDao().get(owner, tid)
            requireCurrent(snapshot)
            db.favoriteDao().insert(
                (existing ?: FavoriteEntity(tid, title, fid, author, ownerUid = owner))
                    .copy(source = "local")
            )
        }
    }

    suspend fun removeLocalFavorite(
        tid: String, session: RequestPreferences? = null,
        selection: ServerFavoriteSelection? = null
    ) {
        val snapshot = requireSession(session)
        val owner = ownerOf(snapshot.uid)
        db.withTransaction {
            requireCurrent(snapshot)
            val existing = db.favoriteDao().get(owner, tid) ?: return@withTransaction
            if (existing.source == "local") {
                val hasCloud = selection?.selectedIds?.isNotEmpty()
                    ?: db.serverFavoriteDao().memberships(owner, tid).isNotEmpty()
                requireCurrent(snapshot)
                if (!hasCloud) {
                    db.favoriteDao().deleteByTid(owner, tid)
                } else {
                    if (selection != null) replaceServerMemberships(owner, tid, selection, selection.selectedIds)
                    db.favoriteDao().insert(existing.copy(source = "server"))
                }
            }
        }
    }

    suspend fun addFavorite(
        tid: String, title: String, fid: String = "", author: String = "",
        folderId: String, selection: ServerFavoriteSelection,
        session: RequestPreferences? = null
    ): Result<ServerFavoriteSelection> {
        return try {
            val snapshot = requireSession(session)
            require(snapshot.uid.isNotBlank()) { "请先登录 NGA 再使用云收藏" }
            val owner = ownerOf(snapshot.uid)
            require(selection.folders.any { it.id == folderId }) { "收藏文件夹已变化，请重新打开列表" }
            require(folderId !in selection.selectedIds) { "该帖已在所选文件夹中" }
            requireCurrent(snapshot)
            signedFavorites.add(snapshot, folderId, tid)
            requireCurrent(snapshot)
            check(tid in signedFavoriteTidSet(snapshot, folderId)) {
                "NGA 尚未确认此帖加入所选文件夹，请重新读取核对"
            }
            val confirmed = loadServerFavoriteSelection(tid, snapshot).getOrThrow()
            check(confirmed.folders.any { it.id == folderId } && folderId in confirmed.selectedIds) {
                "NGA 尚未确认此帖加入所选文件夹，请重新读取核对"
            }
            db.withTransaction {
                requireCurrent(snapshot)
                replaceServerMemberships(owner, tid, confirmed, confirmed.selectedIds)
                if (db.favoriteDao().get(owner, tid) == null) {
                    db.favoriteDao().insert(FavoriteEntity(
                        tid = tid, title = title, fid = fid, author = author,
                        folder = "来自 NGA", ownerUid = owner, source = "server"
                    ))
                }
            }
            Result.success(confirmed)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(IllegalStateException("NGA 收藏未确认：${error.message ?: "请重新打开文件夹核对"}", error))
        }
    }

    /** The NGA web picker creates a folder with folder=-1 when the user chooses it. */
    suspend fun createFavoriteFolderAndAdd(
        tid: String, title: String, fid: String = "", author: String = "",
        selection: ServerFavoriteSelection, session: RequestPreferences? = null
    ): Result<ServerFavoriteSelection> = try {
        val snapshot = requireSession(session)
        require(snapshot.uid.isNotBlank()) { "请先登录 NGA 再使用云收藏" }
        requireCurrent(snapshot)
        val mutationRaw = preprocess(api.addServerFavorite(folder = "-1", tid = tid, session = snapshot))
        // The server may use a different success message when it creates a folder.
        // Confirm by reading the new server folder and topic membership before caching it.
        val responseCheck = runCatching { parseFavoriteMutationResponse(mutationRaw, add = true) }
        if (responseCheck.isFailure) Log.w("NgaFavorites", "new_folder response needs read-back confirmation")
        requireCurrent(snapshot)
        val (folders, byFolder) = fetchServerFavoriteSnapshot(snapshot)
        val selected = byFolder.filterValues { threads -> threads.any { it.tid == tid } }
            .keys.mapTo(mutableSetOf()) { it.id }
        val newFolderIds = folders.mapTo(mutableSetOf()) { it.id } -
            selection.folders.mapTo(mutableSetOf()) { it.id }
        check((selected intersect newFolderIds).isNotEmpty()) {
            "NGA 已接收请求，但新文件夹中的主题尚未确认，请重新读取文件夹"
        }
        val owner = ownerOf(snapshot.uid)
        db.withTransaction {
            requireCurrent(snapshot)
            replaceServerMemberships(owner, tid,
                ServerFavoriteSelection(folders, selected, selection.hasLocalCopy), selected)
            if (db.favoriteDao().get(owner, tid) == null) {
                db.favoriteDao().insert(FavoriteEntity(
                    tid = tid, title = title, fid = fid, author = author,
                    folder = "来自 NGA", ownerUid = owner, source = "server"
                ))
            }
        }
        Result.success(ServerFavoriteSelection(folders, selected, selection.hasLocalCopy))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(IllegalStateException(
            "NGA 新建收藏夹结果未确认：${error.message ?: "请重新读取文件夹核对"}", error
        ))
    }

    suspend fun removeFavorite(
        tid: String, folderId: String, selection: ServerFavoriteSelection,
        session: RequestPreferences? = null
    ): Result<ServerFavoriteSelection> = try {
            val snapshot = requireSession(session)
            val owner = ownerOf(snapshot.uid)
            require(folderId in selection.selectedIds && selection.folders.any { it.id == folderId }) {
                "该帖不在所选 NGA 收藏文件夹中，请重新打开列表"
            }
            val (freshFolders, freshTopics) = fetchServerFavoriteSnapshot(snapshot)
            val freshFolder = freshFolders.singleOrNull { it.id == folderId }
                ?: error("收藏文件夹已变化，请重新读取")
            val members = freshTopics[freshFolder].orEmpty().map { it.tid }
            check(tid in members) { "该帖已不在此收藏文件夹，请重新读取" }
            check(members.size > 1) {
                "文件夹只剩此主题，请重新读取并确认是否删除收藏夹"
            }
            requireCurrent(snapshot)
            signedFavorites.remove(snapshot, folderId, tid)
            requireCurrent(snapshot)
            check(tid !in signedFavoriteTidSet(snapshot, folderId)) {
                "NGA 尚未确认此帖从所选文件夹移除，请重新读取核对"
            }
            val confirmed = loadServerFavoriteSelection(tid, snapshot).getOrThrow()
            check(confirmed.folders.any { it.id == folderId } && folderId !in confirmed.selectedIds) {
                "NGA 尚未确认此帖从所选文件夹移除，请重新读取核对"
            }
            db.withTransaction {
                requireCurrent(snapshot)
                replaceServerMemberships(owner, tid, confirmed, confirmed.selectedIds)
                if (confirmed.selectedIds.isEmpty()) {
                    db.favoriteDao().deleteServerCache(owner, tid)
                }
            }
            Result.success(confirmed)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(IllegalStateException("NGA 收藏删除未确认：${error.message ?: "请重新打开文件夹核对"}", error))
        }

    /** NGA does not remove the final topic from a folder. Deleting that folder needs explicit UI confirmation. */
    suspend fun removeLastFavoriteAndFolder(
        tid: String, folderId: String, folderName: String,
        selection: ServerFavoriteSelection, session: RequestPreferences? = null
    ): Result<ServerFavoriteSelection> = try {
        val snapshot = requireSession(session)
        require(snapshot.uid.isNotBlank()) { "请先登录 NGA" }
        require(folderId in selection.selectedIds &&
            selection.folders.any { it.id == folderId && it.name == folderName && it.count == 1 }) {
            "收藏文件夹已变化，请重新读取后确认"
        }
        // This is a fresh, complete preflight. A stale dialog must never delete a folder
        // that now contains another topic or belongs to a different account revision.
        val (beforeFolders, beforeTopics) = fetchServerFavoriteSnapshot(snapshot)
        val target = beforeFolders.singleOrNull { it.id == folderId }
            ?: error("收藏文件夹已变化，请重新读取后确认")
        check(target.name == folderName && target.count == 1 &&
            beforeTopics[target]?.map { it.tid } == listOf(tid)) {
            "收藏文件夹内容已变化，请重新读取后确认"
        }
        check(signedFavoriteTidSet(snapshot, folderId) == setOf(tid)) {
            "NGA 当前收藏内容与网页读取不一致，请重新读取后确认"
        }
        requireCurrent(snapshot)
        signedFavorites.deleteFolder(snapshot, folderId)
        requireCurrent(snapshot)
        val (afterFolders, afterTopics) = fetchServerFavoriteSnapshot(snapshot)
        check(afterFolders.none { it.id == folderId }) {
            "NGA 尚未确认删除收藏文件夹，请重新读取核对"
        }
        val remainingBefore = beforeFolders.mapTo(mutableSetOf()) { it.id } - folderId
        check(afterFolders.mapTo(mutableSetOf()) { it.id }.containsAll(remainingBefore)) {
            "NGA 未完整返回其他收藏文件夹，原有缓存保持不变"
        }
        // The complete post-write snapshot also handles deleting the account's only folder.
        // It never removes local-only copies and runs atomically after authoritative readback.
        applyServerFavoriteSnapshot(snapshot, afterFolders, afterTopics)
        val selected = afterTopics.filterValues { topics -> topics.any { it.tid == tid } }
            .keys.mapTo(mutableSetOf()) { it.id }
        Result.success(ServerFavoriteSelection(afterFolders, selected, selection.hasLocalCopy))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(IllegalStateException(
            "NGA 收藏夹删除未确认：${error.message ?: "请重新读取文件夹核对"}", error
        ))
    }

    /**
     * Read every NGA folder before applying a single atomic snapshot. Existing local labels
     * remain local; the server memberships are stored separately by folder ID.
     */
    suspend fun syncServerFavorites(session: RequestPreferences? = null): Result<Int> = try {
        val snapshot = requireSession(session)
        require(snapshot.uid.isNotBlank()) { "请先登录再同步收藏" }
        val (folders, byFolder) = fetchServerFavoriteSnapshot(snapshot)
        check(folders.isNotEmpty()) { "NGA 未返回收藏文件夹，原有收藏保持不变" }
        Result.success(applyServerFavoriteSnapshot(snapshot, folders, byFolder))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun fetchServerFavoriteSnapshot(
        snapshot: RequestPreferences
    ): Pair<List<ServerFavoriteFolder>, Map<ServerFavoriteFolder, List<ThreadItem>>> {
        requireCurrent(snapshot)
        val foldersById = linkedMapOf<String, ServerFavoriteFolder>()
        for (folderPage in 1..100) {
            requireCurrent(snapshot)
            val response = api.listServerFavoriteFolders(page = folderPage, session = snapshot)
            Log.i("NgaFavorites", "list_folder method=POST page=$folderPage status=${response.code()}")
            check(response.isSuccessful) { "NGA 收藏文件夹读取失败 (HTTP ${response.code()})" }
            val raw = response.body() ?: throw IllegalStateException("NGA 收藏文件夹响应为空")
            val page = parseServerFavoriteFolderPage(preprocess(raw))
            val previousSize = foldersById.size
            page.folders.forEach { folder -> foldersById[folder.id] = folder }
            Log.i("NgaFavorites", "list_folder page=$folderPage count=${page.folders.size} more=${page.hasMore}")
            if (!page.hasMore) break
            check(folderPage < 100 && foldersById.size > previousSize) {
                "NGA 收藏文件夹分页未完整返回，原有缓存保持不变"
            }
        }
        val folders = foldersById.values.sortedWith(
            compareByDescending<ServerFavoriteFolder> { it.isDefault }.thenBy { it.id.toInt() }
        )
        requireCurrent(snapshot)
        val byFolder = folders.associateWith { folder ->
            collectFavoritePages { pageNumber ->
                requireCurrent(snapshot)
                val page = parseThreadsOffMain(api.threadList(
                    favor = folder.id.toInt(), page = pageNumber, session = snapshot
                ))
                requireCurrent(snapshot)
                page
            }.also { threads ->
                Log.i("NgaFavorites", "folder_topics folder=${folder.id} topics=${threads.size}")
                check(threads.size >= folder.count) {
                    "NGA 文件夹 ${folder.name} 仅返回 ${threads.size}/${folder.count} 个主题，已停止同步"
                }
            }
        }
        return folders to byFolder
    }

    private suspend fun replaceServerMemberships(
        owner: String, tid: String, selection: ServerFavoriteSelection, selectedIds: Set<String>
    ) {
        val favoriteDao = db.serverFavoriteDao()
        selection.folders.forEach { folder ->
            favoriteDao.putFolder(ServerFavoriteFolderEntity(
                owner, folder.id, folder.name, folder.count, folder.isDefault
            ))
        }
        favoriteDao.clearMembershipsForTid(owner, tid)
        selectedIds.forEach { folderId ->
            favoriteDao.putMembership(ServerFavoriteMembershipEntity(owner, tid, folderId))
        }
    }

    private suspend fun applyServerFavoriteSnapshot(
        snapshot: RequestPreferences,
        folders: List<ServerFavoriteFolder>,
        byFolder: Map<ServerFavoriteFolder, List<ThreadItem>>
    ): Int {
        val owner = ownerOf(snapshot.uid)
        var added = 0
        db.withTransaction {
            requireCurrent(snapshot)
            val oldServerTids = db.serverFavoriteDao().allMemberships(owner).mapTo(mutableSetOf()) { it.tid }
            db.serverFavoriteDao().clearMemberships(owner)
            db.serverFavoriteDao().clearFolders(owner)
            byFolder.forEach { (folder, threads) ->
                db.serverFavoriteDao().putFolder(ServerFavoriteFolderEntity(
                    owner, folder.id, folder.name, folder.count, folder.isDefault
                ))
                threads.forEach { thread ->
                    db.serverFavoriteDao().putMembership(ServerFavoriteMembershipEntity(owner, thread.tid, folder.id))
                    oldServerTids.remove(thread.tid)
                    if (db.favoriteDao().get(owner, thread.tid) == null) {
                        db.favoriteDao().insert(FavoriteEntity(
                            tid = thread.tid,
                            title = thread.subject.ifBlank { "主题 ${thread.tid}" },
                            fid = "", author = thread.author, folder = "来自 NGA",
                            ownerUid = owner, source = "server"
                        ))
                        added++
                    }
                }
            }
            oldServerTids.forEach { db.favoriteDao().deleteServerCache(owner, it) }
        }
        return added
    }

    suspend fun moveFavorite(tid: String, folder: String, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        db.favoriteDao().updateFolder(ownerOf(snapshot.uid), tid, folder.trim().ifBlank { "默认" })
    }

    // ---------- Reading history ----------

    fun history(): Flow<List<HistoryEntity>> = prefs.uid.flatMapLatest {
        db.historyDao().all(ownerOf(it))
    }

    fun latestHistory(): Flow<List<HistoryEntity>> = prefs.uid.flatMapLatest {
        db.historyDao().latest(ownerOf(it))
    }

    fun visitedTids(): Flow<Set<String>> = prefs.uid.flatMapLatest {
        db.historyDao().visitedTids(ownerOf(it))
    }.map { it.toHashSet() }.flowOn(Dispatchers.Default)

    suspend fun history(tid: String, session: RequestPreferences? = null): HistoryEntity? =
        db.historyDao().get(ownerOf(requireSession(session).uid), tid)

    suspend fun recordHistory(
        tid: String, title: String, author: String, fid: String,
        session: RequestPreferences? = null
    ) {
        val snapshot = requireSession(session)
        val owner = ownerOf(snapshot.uid)
        val dao = db.historyDao()
        requireCurrent(snapshot)
        dao.insertIfAbsent(
            HistoryEntity(
                tid = tid,
                title = title.ifBlank { "（无标题）" },
                author = author.ifBlank { "" },
                fid = fid.ifBlank { "" },
                lastVisited = System.currentTimeMillis(),
                ownerUid = owner
            )
        )
        requireCurrent(snapshot)
        // A metadata refresh must never replace a floor saved by a concurrent reader.
        dao.updateMetadata(owner, tid, title.ifBlank { "" }, author.ifBlank { "" },
            fid.ifBlank { "" }, System.currentTimeMillis())
    }

    suspend fun updateHistoryFloor(tid: String, floor: Int, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        db.historyDao().updateFloor(ownerOf(snapshot.uid), tid, floor.coerceAtLeast(0))
    }

    suspend fun removeHistory(tid: String, session: RequestPreferences? = null) =
        db.historyDao().deleteByTid(ownerOf(requireSession(session).uid), tid)

    suspend fun clearHistory(session: RequestPreferences? = null) =
        db.historyDao().clear(ownerOf(requireSession(session).uid))

    // ---------- Favorite boards ----------

    private fun boardKey(fid: String, stid: String?): String =
        stid?.takeIf { it.isNotBlank() }?.let { "stid:$it" } ?: "fid:$fid"

    fun favoriteBoards(): Flow<List<Board>> = prefs.uid.flatMapLatest { uid ->
        db.favoriteBoardDao().all(ownerOf(uid))
    }.map { items ->
        items.map { item ->
            Board(
                fid = item.fid,
                stid = item.stid.takeIf { it.isNotBlank() },
                name = item.name,
                info = item.info,
                categoryName = "收藏版块",
                groupName = "收藏版块",
                iconUrl = NgaResourceUrls.boardIcon(item.fid, item.stid.takeIf { it.isNotBlank() })
            )
        }
    }

    suspend fun isFavoriteBoard(
        fid: String, stid: String?, session: RequestPreferences? = null
    ): Boolean = db.favoriteBoardDao().get(
        ownerOf(requireSession(session).uid), boardKey(fid, stid)
    ) != null

    suspend fun addFavoriteBoard(
        fid: String, stid: String?, name: String, info: String = "",
        session: RequestPreferences? = null
    ) {
        val snapshot = requireSession(session)
        db.favoriteBoardDao().insert(
            FavoriteBoardEntity(
                key = boardKey(fid, stid),
                fid = fid,
                stid = stid.orEmpty(),
                name = name,
                info = info,
                ownerUid = ownerOf(snapshot.uid)
            )
        )
    }

    suspend fun removeFavoriteBoard(fid: String, stid: String?, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        db.favoriteBoardDao().deleteByKey(ownerOf(snapshot.uid), boardKey(fid, stid))
    }

    suspend fun reorderFavoriteBoards(boards: List<Board>, session: RequestPreferences? = null) {
        val snapshot = requireSession(session)
        val newestOrder = System.currentTimeMillis()
        db.withTransaction {
            requireCurrent(snapshot)
            boards.forEachIndexed { index, board ->
                requireCurrent(snapshot)
                db.favoriteBoardDao().updateOrder(
                    ownerUid = ownerOf(snapshot.uid),
                    key = boardKey(board.fid, board.stid),
                    orderValue = newestOrder - index
                )
            }
        }
    }

    // ---------- Login state ----------

    fun isLoggedIn() = prefs.isLoggedIn
    fun userName() = prefs.uname
}
