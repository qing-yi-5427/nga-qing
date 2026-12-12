package com.qingyi5427.ngaqing.ui.post

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.model.Post
import com.qingyi5427.ngaqing.data.model.LEGACY_POST_PAGE_SIZE
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import com.qingyi5427.ngaqing.data.local.replyDraftKey
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import com.qingyi5427.ngaqing.data.repository.ServerFavoriteSelection
import com.qingyi5427.ngaqing.ui.compose.DraftFeedback
import com.qingyi5427.ngaqing.ui.compose.DraftWrites
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import android.util.Log
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface PostUiState {
    data object Loading : PostUiState
    @Immutable
    data class Success(
        val posts: List<Post>,
        val page: Int,
        val totalPages: Int,
        val fromCache: Boolean = false,
        val users: Map<String, String> = emptyMap(),
        val renderData: Map<String, PostRenderData> = emptyMap(),
        val cacheReason: String? = null,
        val pageSize: Int = LEGACY_POST_PAGE_SIZE
    ) : PostUiState
    data class Error(val raw: String, val msg: String) : PostUiState
}

sealed interface FavoriteFolderUiState {
    data object Closed : FavoriteFolderUiState
    data object Loading : FavoriteFolderUiState
    data class Ready(val selection: ServerFavoriteSelection) : FavoriteFolderUiState
    data class Error(val message: String) : FavoriteFolderUiState
}

internal data class ReadingPosition(val page: Int, val floor: Int)

internal fun replyUnavailableReason(state: PostUiState, cacheOnly: Boolean): String? = when {
    cacheOnly -> "缓存模式下可以编辑草稿，联网后发送"
    state is PostUiState.Loading -> "主题正在加载，草稿仍可编辑"
    state !is PostUiState.Success || state.posts.firstOrNull()?.fid.isNullOrBlank() ->
        "暂时无法发送，草稿仍可编辑"
    else -> null
}

internal fun restoreReadingPosition(
    savedFloor: Int?,
    savedPage: Int?,
    historyFloor: Int?,
    pageSize: Int = LEGACY_POST_PAGE_SIZE
): ReadingPosition {
    val floor = savedFloor?.coerceAtLeast(0) ?: historyFloor?.coerceAtLeast(0)
    val page = floor?.let { pageForFloor(it, pageSize) } ?: savedPage?.coerceAtLeast(1) ?: 1
    return ReadingPosition(page, floor ?: firstFloorOfPage(page, pageSize))
}

internal fun pageForFloor(floor: Int, pageSize: Int): Int =
    floor.coerceAtLeast(0) / pageSize.coerceAtLeast(1) + 1

/** Let LazyColumn keep the visible row, its paragraph and its exact offset on a refresh. */
internal fun refreshKeepsAnchor(previous: List<Post>, fresh: List<Post>, floor: Int): Boolean {
    val anchor = previous.firstOrNull { it.lou == floor } ?: return false
    return fresh.any { it.renderKey() == anchor.renderKey() }
}

private fun firstFloorOfPage(page: Int, pageSize: Int): Int = (page - 1) * pageSize
private fun readerPageCount(rows: Int, pageSize: Int): Int = pageForFloor(rows - 1, pageSize)

@Immutable
data class ReplyTarget(
    val pid: String,
    val author: String,
    val floor: Int,
    val quote: Boolean
)

@HiltViewModel
class PostViewModel @Inject constructor(
    private val repo: NgaRepository,
    private val loginHelper: LoginHelper,
    prefs: UserPreferences,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    val tid: String = savedStateHandle.get<String>("tid") ?: ""
    private val entryDraftKind = savedStateHandle.get<String>("draftKind")
    val openDraftOnEntry = entryDraftKind in setOf("topic", "reply", "quote")
    private val notificationPage = savedStateHandle.get<Int>("notificationPage")?.takeIf { it > 0 }
    private val notificationPid = savedStateHandle.get<String>("pid")?.takeIf { it.isNotBlank() }
    private var pendingNotification =
        notificationPid != null && savedStateHandle.get<Int>("readingFloor") == null
    private val _notificationTargetMissing = MutableStateFlow(false)
    val notificationTargetMissing: StateFlow<Boolean> = _notificationTargetMissing.asStateFlow()

    private val _subject = MutableStateFlow("")
    val subject: StateFlow<String> = _subject.asStateFlow()

    private val _page = MutableStateFlow(1)
    val page: StateFlow<Int> = _page.asStateFlow()

    private val _totalPages = MutableStateFlow(1)
    val totalPages: StateFlow<Int> = _totalPages.asStateFlow()

    private val _uiState = MutableStateFlow<PostUiState>(PostUiState.Loading)
    val uiState: StateFlow<PostUiState> = _uiState.asStateFlow()

    private val _favorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _favorite.asStateFlow()
    private val _favoriteError = MutableStateFlow<String?>(null)
    val favoriteError: StateFlow<String?> = _favoriteError.asStateFlow()
    private val _favoriteFolderUiState = MutableStateFlow<FavoriteFolderUiState>(FavoriteFolderUiState.Closed)
    val favoriteFolderUiState: StateFlow<FavoriteFolderUiState> = _favoriteFolderUiState.asStateFlow()
    private val _favoriteBusy = MutableStateFlow(false)
    val favoriteBusy: StateFlow<Boolean> = _favoriteBusy.asStateFlow()
    private var favoriteFolderJob: Job? = null
    private var favoriteFolderGeneration = 0L

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()
    private var retryTail = false
    private val _refreshError = MutableStateFlow<String?>(null)
    val refreshError: StateFlow<String?> = _refreshError.asStateFlow()

    private val _replying = MutableStateFlow(false)
    val replying: StateFlow<Boolean> = _replying.asStateFlow()

    private val _replyResult = MutableStateFlow<String?>(null)
    val replyResult: StateFlow<String?> = _replyResult.asStateFlow()
    private val _replyTarget = MutableStateFlow<ReplyTarget?>(null)
    val replyTarget: StateFlow<ReplyTarget?> = _replyTarget.asStateFlow()
    private val _draftContent = MutableStateFlow("")
    val draftContent: StateFlow<String> = _draftContent.asStateFlow()
    private val _draftFeedback = MutableStateFlow(if (openDraftOnEntry) DraftFeedback.Loading else DraftFeedback.Idle)
    internal val draftFeedback = _draftFeedback.asStateFlow()
    private val _watching = MutableStateFlow(false)
    val watching: StateFlow<Boolean> = _watching.asStateFlow()
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    private val _targetFloor = MutableStateFlow<Int?>(null)
    val targetFloor: StateFlow<Int?> = _targetFloor.asStateFlow()
    private val _totalRows = MutableStateFlow(0)
    val totalRows: StateFlow<Int> = _totalRows.asStateFlow()
    private val _onlyAuthor = MutableStateFlow(false)
    val onlyAuthor: StateFlow<Boolean> = _onlyAuthor.asStateFlow()
    val ngaDomain: StateFlow<String> =
        prefs.ngaDomain.stateIn(viewModelScope, SharingStarted.Eagerly, NgaDomains.DEFAULT_HOST)
    private val _webCookiesReady = MutableStateFlow(false)
    val webCookiesReady: StateFlow<Boolean> = _webCookiesReady.asStateFlow()
    private val _opAuthorId = MutableStateFlow("")
    private var threadAuthor: String = ""
    private var threadFid: String = ""
    private var pageJob: Job? = null
    private var pageGeneration = 0L
    private var readerPageSize = savedStateHandle.get<Int>("readingPageSize")
        ?.takeIf { it > 0 } ?: LEGACY_POST_PAGE_SIZE
    private var exactFloorTarget: Int? = null
    private var startAtFirstFloor = false
    private var draftLoadJob: Job? = null
    private var draftVersion = 0L
    private val unsavedDrafts = mutableMapOf<String, String>()
    @Volatile private var session: RequestPreferences? = null
    private val _replySucceeded = MutableStateFlow(false)
    val replySucceeded: StateFlow<Boolean> = _replySucceeded.asStateFlow()

    init {
        val savedReply = savedStateHandle.get<Bundle>("replyDraftTarget")
        val interruptedReply = savedStateHandle.get<String>("replyDraftPending")
        viewModelScope.launch {
            val owner = repo.captureSession()
            session = owner
            _favorite.value = repo.isFavorite(tid, owner)
            _watching.value = repo.isWatching(tid, owner)
            if (draftLoadJob == null && (savedReply != null || openDraftOnEntry)) {
                val target = if (savedReply != null) {
                    savedReply.getString("pid")?.let { pid ->
                        ReplyTarget(pid, savedReply.getString("author").orEmpty(), savedReply.getInt("floor"),
                            savedReply.getBoolean("quote"))
                    }
                } else {
                    savedStateHandle.get<String>("draftPid")?.takeIf(String::isNotBlank)?.let { pid ->
                        ReplyTarget(pid, "", 0, quote = entryDraftKind == "quote")
                    }
                }
                loadReplyDraft(target, interruptedReply)
            }
            // A just-popped reader may still be finishing its confirmed floor
            // write. Do not restore an older DB floor while that write is pending.
            if (!fromNotification) awaitPendingHistoryFloor(owner.uid, tid)
            val history = repo.history(tid, owner)
            _subject.value = history?.title.orEmpty()
            val anchor = savedStateHandle.get<Int>("readingFloor")
                ?: history?.lastFloor?.takeIf { it > 0 && !fromNotification }
            val restored = restoreReadingPosition(
                anchor,
                savedStateHandle.get<Int>("readingPage") ?: notificationPage,
                null,
                readerPageSize
            )
            exactFloorTarget = anchor.takeUnless { pendingNotification }
            startAtFirstFloor = exactFloorTarget == null && !pendingNotification
            _targetFloor.value = restored.floor.takeUnless { pendingNotification }
            load(restored.page)
        }
    }

    var cacheOnly by androidx.compose.runtime.mutableStateOf(false)
        private set

    private var requestedPage = 1
    private val fromNotification get() = notificationPage != null || notificationPid != null

    fun toggleCache(page: Int) {
        cacheOnly = !cacheOnly
        exactFloorTarget = savedStateHandle["readingFloor"]
        load(if (_uiState.value is PostUiState.Error) requestedPage else page)
    }

    private suspend fun readPage(page: Int, authorId: String?) =
        if (cacheOnly) repo.getCachedPosts(tid, page, authorId) else repo.getPosts(tid, page, authorId)

    fun load(page: Int = _page.value, showLoading: Boolean = true) {
        val p = page.coerceAtLeast(1)
        requestedPage = p
        pageJob?.cancel()
        val request = ++pageGeneration
        _isLoadingMore.value = false
        _loadError.value = null
        _refreshError.value = null
        retryTail = false
        _isRefreshing.value = !showLoading
        if (showLoading) _uiState.value = PostUiState.Loading
        val authorId = _opAuthorId.value.takeIf { _onlyAuthor.value && it.isNotBlank() }
        val anchor = if (showLoading) exactFloorTarget else savedStateHandle.get<Int>("readingFloor")
        pageJob = viewModelScope.launch {
            var loadedPage = p
            var result = readPage(p, authorId)
            val targetPid = notificationPid.takeIf { pendingNotification }
            if (targetPid != null && !cacheOnly && result.posts.none { it.pid == targetPid }) {
                val resolved = session?.let { repo.locatePostPage(tid, targetPid, it) }
                if (resolved != null && resolved != p) {
                    val targetPage = readPage(resolved, authorId)
                    if (targetPage.error == null || result.error != null) {
                        result = targetPage
                        loadedPage = resolved
                    }
                }
            } else if (targetPid == null && anchor != null && authorId == null && result.error == null) {
                val actualSize = result.pageSize.takeIf { it > 0 } ?: readerPageSize
                val actualPage = pageForFloor(anchor, actualSize)
                    .coerceAtMost(readerPageCount(result.totalRows, actualSize))
                if (actualPage != p && result.posts.none { it.lou == anchor }) {
                    result = readPage(actualPage, authorId)
                    loadedPage = actualPage
                }
            }
            if (request != pageGeneration) return@launch
            if (!showLoading && !cacheOnly && result.fromCache && _uiState.value is PostUiState.Success) {
                // A network fallback can be older than the visible page, or omit appended pages.
                _refreshError.value = "刷新失败，已保留当前内容"
                _isRefreshing.value = false
                return@launch
            }
            requestedPage = loadedPage
            val error = result.error
            if (error != null) {
                if (showLoading || _uiState.value !is PostUiState.Success) {
                    _uiState.value = PostUiState.Error(result.raw, error)
                } else _refreshError.value = "刷新失败，已保留当前内容"
                _isRefreshing.value = false
                return@launch
            }
            _subject.value = result.subject.ifBlank {
                result.posts.firstOrNull()?.subject?.takeIf { it.isNotBlank() } ?: _subject.value
            }
            if (result.authorId.isNotBlank()) _opAuthorId.value = result.authorId
            if (result.author.isNotBlank()) threadAuthor = result.author
            if (result.fid.isNotBlank()) threadFid = result.fid
            _totalRows.value = result.totalRows
            applyPageSize(result.pageSize)
            _totalPages.value = readerPageCount(result.totalRows, readerPageSize)
            // Parsing and Room are independent, but both must finish before publishing Success.
            val rendering = async(Dispatchers.Default) { prepareRenderData(result.posts, result.users) }
            // The reader may confirm a floor as soon as Success becomes visible.
            // Ensure its account-scoped history row exists before that can happen.
            try {
                if (!cacheOnly && !fromNotification) {
                    session?.let { repo.recordHistory(tid, _subject.value, result.author, result.fid, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NgaHistory", "阅读记录更新失败", e)
            }
            val renderData = rendering.await()
            if (request != pageGeneration) return@launch
            if (targetPid != null) {
                val floor = result.posts.firstOrNull { it.pid == targetPid }?.lou
                _targetFloor.value = floor
                _notificationTargetMissing.value = floor == null
            } else if (startAtFirstFloor) {
                _targetFloor.value = result.posts.firstOrNull()?.lou
            } else if (anchor != null) {
                val old = _uiState.value as? PostUiState.Success
                val latest = savedStateHandle.get<Int>("readingFloor") ?: anchor
                // A manual refresh can finish while the user is still reading a long floor.
                // Explicit page/floor jumps still target the requested row with zero offset.
                _targetFloor.value = if (!showLoading && old != null &&
                    refreshKeepsAnchor(old.posts, result.posts, latest)) null else anchor
            }
            _page.value = loadedPage
            savedStateHandle["readingPage"] = loadedPage
            _uiState.value = PostUiState.Success(
                result.posts,
                loadedPage,
                _totalPages.value,
                result.fromCache,
                result.users,
                renderData,
                result.cacheReason,
                readerPageSize
            )
            _isRefreshing.value = false
        }
    }

    fun retryPage() = load(requestedPage)

    fun refresh() {
        if (_isRefreshing.value) return
        when (_uiState.value) {
            PostUiState.Loading -> return
            is PostUiState.Error -> retryPage()
            is PostUiState.Success -> {
                val floor = savedStateHandle.get<Int>("readingFloor")
                val visiblePage = if (_onlyAuthor.value) _page.value
                    else floor?.let { pageForFloor(it, readerPageSize) } ?: _page.value
                load(visiblePage, showLoading = false)
            }
        }
    }

    fun webReadPath(): String = notificationPid?.let { "read.php?pid=${android.net.Uri.encode(it)}&to=1" }
        ?: "read.php?tid=${android.net.Uri.encode(tid)}&page=$requestedPage"

    suspend fun prepareWebCookies() {
        _webCookiesReady.value = false
        try {
            val owner = session ?: repo.captureSession()
            if (!repo.isSessionCurrent(owner)) return
            loginHelper.syncAuthCookies()
            _webCookiesReady.value = repo.isSessionCurrent(owner)
        } catch (_: TimeoutCancellationException) {
            // The transaction runner can time out while waiting for the system WebView.
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep the WebView unmounted. The user can retry without reloading native posts.
        }
    }

    /** 追加式加载下一页（无限滚动 / 手动翻下一页都走这里）。 */
    fun loadMore() = append(retry = false)

    fun retryMore() = append(retry = true)

    private fun append(retry: Boolean) {
        val cur = _uiState.value as? PostUiState.Success ?: return
        if (_isLoadingMore.value || _isRefreshing.value || _targetFloor.value != null) return
        if (!retry && _loadError.value != null) return
        val next = cur.page + 1
        if (next > cur.totalPages) return
        _isLoadingMore.value = true
        _loadError.value = null
        pageJob?.cancel()
        val request = ++pageGeneration
        val authorId = _opAuthorId.value.takeIf { _onlyAuthor.value && it.isNotBlank() }
        pageJob = viewModelScope.launch {
            val result = readPage(next, authorId)
            if (request != pageGeneration) return@launch
            if (result.error != null) {
                _loadError.value = result.error
                _isLoadingMore.value = false
                return@launch
            }
            val combined = withContext(Dispatchers.Default) {
                val added = result.posts.filterNot { it.renderKey() in cur.renderData }.distinctBy { it.renderKey() }
                val merged = cur.posts + added
                val users = cur.users + result.users
                val newRenderData = prepareRenderData(added, users, cur.renderData)
                cur.copy(posts = merged, page = next, fromCache = cur.fromCache || result.fromCache,
                    users = users, renderData = cur.renderData + newRenderData,
                    cacheReason = result.cacheReason ?: cur.cacheReason)
            }
            if (request != pageGeneration) return@launch
            applyPageSize(result.pageSize)
            _totalPages.value = readerPageCount(result.totalRows, readerPageSize)
            _totalRows.value = result.totalRows
            _page.value = next
            _uiState.value = combined.copy(totalPages = _totalPages.value, pageSize = readerPageSize)
            _isLoadingMore.value = false
        }
    }

    /** 发表回复；有目标楼层时使用 NGA 标准 reply/quote 参数。 */
    fun reply(content: String) {
        if (_replying.value || _replySucceeded.value || _draftFeedback.value == DraftFeedback.Loading ||
            _draftFeedback.value == DraftFeedback.RestoreFailed) return
        val state = _uiState.value
        replyUnavailableReason(state, cacheOnly)?.let { reason ->
            _replyResult.value = reason
            return
        }
        val fid = (state as PostUiState.Success).posts.first().fid
        val text = content.trim()
        if (text.isBlank()) {
            _replyResult.value = "回复内容不能为空"
            return
        }
        _replying.value = true
        _replyResult.value = null
        _replySucceeded.value = false
        val target = _replyTarget.value
        val key = keyForReply(target)
        val owner = session
        viewModelScope.launch {
            if (owner == null || !repo.isSessionCurrent(owner)) {
                _replying.value = false
                _replyResult.value = "账号已切换，请重新打开帖子后再回复"
                return@launch
            }
            val r = repo.publish(
                action = if (target?.quote == true) "quote" else "reply",
                fid = fid,
                tid = tid,
                pid = target?.pid ?: "0",
                content = text,
                session = owner
            )
            val success = r.getOrNull()
            if (success != null) {
                draftVersion++
                DraftWrites.enqueue(DraftWrites.Destination(repo, owner.uid, key), immediate = true) {
                    try {
                        repo.deleteDraft(key, owner)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("NgaDraft", "回复成功后清理草稿失败", e)
                    }
                }
                unsavedDrafts.remove(key)
                savedStateHandle.remove<String>("replyDraftPending")
                savedStateHandle.remove<Bundle>("replyDraftTarget")
                _draftContent.value = ""
                _draftFeedback.value = DraftFeedback.Idle
                _replyTarget.value = null
                _replySucceeded.value = true
                _replyResult.value = success
                _replying.value = false
                if (_onlyAuthor.value) refresh() else refreshTailAfterReply()
            } else {
                if (r.exceptionOrNull() is CancellationException) throw r.exceptionOrNull() as CancellationException
                _replyResult.value = r.exceptionOrNull()?.message ?: "回复失败"
                _replying.value = false
            }
        }
    }

    fun retryRefresh() {
        if (_isRefreshing.value) return
        if (retryTail) refreshTailAfterReply() else refresh()
    }

    /** 回复成功后仅重试读取末页，不再次提交。 */
    private fun refreshTailAfterReply() {
        pageJob?.cancel()
        val request = ++pageGeneration
        _isLoadingMore.value = false
        _loadError.value = null
        _refreshError.value = null
        retryTail = true
        _isRefreshing.value = true
        pageJob = viewModelScope.launch {
            try {
                var target = _totalPages.value.coerceAtLeast(1)
                var result = repo.getPosts(tid, target)
                if (request != pageGeneration) return@launch
                if (result.error == null && !result.fromCache) {
                    val newest = readerPageCount(result.totalRows, result.pageSize.takeIf { it > 0 } ?: readerPageSize)
                    if (newest > target) {
                        target = newest
                        result = repo.getPosts(tid, target)
                    }
                }
                if (request != pageGeneration) return@launch
                if (result.error != null || result.fromCache || result.posts.isEmpty()) {
                    _refreshError.value = "回复已发送，暂时无法更新末页"
                    return@launch
                }
                val renderData = prepareRenderData(result.posts, result.users)
                if (request != pageGeneration) return@launch
                retryTail = false
                applyPageSize(result.pageSize)
                _page.value = target
                requestedPage = target
                savedStateHandle["readingPage"] = target
                _totalRows.value = result.totalRows
                _totalPages.value = readerPageCount(result.totalRows, readerPageSize)
                if (result.subject.isNotBlank()) _subject.value = result.subject
                _targetFloor.value = result.posts.last().lou
                _uiState.value = PostUiState.Success(
                    result.posts, target, _totalPages.value, users = result.users,
                    renderData = renderData, pageSize = readerPageSize
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == pageGeneration) _refreshError.value = "回复已发送，暂时无法更新末页"
                Log.w("NgaPosts", "回复后刷新失败", e)
            } finally {
                if (request == pageGeneration) _isRefreshing.value = false
            }
        }
    }

    fun consumeReplyResult() {
        _replyResult.value = null
        _replySucceeded.value = false
    }

    fun setReplyTarget(post: Post?, quote: Boolean = false) {
        if (_replying.value || (post != null && post.pid.isBlank())) return
        flushReplyDraft()
        loadReplyDraft(post?.let { ReplyTarget(it.pid, it.author, it.lou, quote) })
    }

    fun prepareReplyDraft() = setReplyTarget(null)

    fun retryReplyDraft() = loadReplyDraft(_replyTarget.value)

    private fun keyForReply(target: ReplyTarget?) = replyDraftKey(tid, target?.pid, target?.quote == true)

    private fun loadReplyDraft(target: ReplyTarget?, interruptedEdit: String? = null) {
        draftLoadJob?.cancel()
        val version = ++draftVersion
        val key = keyForReply(target)
        if (interruptedEdit != null) unsavedDrafts[key] = interruptedEdit
        _replyTarget.value = target
        _draftContent.value = ""
        _draftFeedback.value = DraftFeedback.Loading
        savedStateHandle["replyDraftTarget"] = Bundle().apply {
            putString("pid", target?.pid)
            putString("author", target?.author)
            putInt("floor", target?.floor ?: 0)
            putBoolean("quote", target?.quote == true)
        }
        savedStateHandle.remove<String>("replyDraftPending")
        unsavedDrafts[key]?.let { savedStateHandle["replyDraftPending"] = it }
        draftLoadJob = viewModelScope.launch {
            try {
                val owner = session ?: repo.captureSession().also { session = it }
                DraftWrites.await(DraftWrites.Destination(repo, owner.uid, key))
                val saved = repo.replyDraft(tid, key, owner)
                if (version != draftVersion) return@launch
                if (target != null && target.author.isBlank() && saved != null) {
                    _replyTarget.value = target.copy(author = saved.targetAuthor, floor = saved.targetFloor)
                }
                val pending = interruptedEdit ?: unsavedDrafts[key]
                _draftContent.value = pending ?: saved?.content.orEmpty()
                _draftFeedback.value = when {
                    pending != null -> DraftFeedback.SaveFailed
                    saved != null -> DraftFeedback.Restored
                    else -> DraftFeedback.Idle
                }
                if (pending != null) {
                    savedStateHandle["replyDraftPending"] = pending
                    if (interruptedEdit != null) saveDraft(pending, immediate = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NgaDraft", "回复草稿读取失败", e)
                if (version == draftVersion) _draftFeedback.value = DraftFeedback.RestoreFailed
            }
        }
    }

    fun saveDraft(content: String, immediate: Boolean = false) {
        val owner = session ?: return
        if (_draftFeedback.value == DraftFeedback.Loading ||
            _draftFeedback.value == DraftFeedback.RestoreFailed) return
        if (content == _draftContent.value && _draftFeedback.value != DraftFeedback.SaveFailed &&
            !(immediate && _draftFeedback.value == DraftFeedback.Saving)) return

        val target = _replyTarget.value
        val key = keyForReply(target)
        val item = DraftEntity(key = key, kind = if (target?.quote == true) "quote" else "reply",
            tid = tid, fid = threadFid, targetPid = target?.pid.orEmpty(),
            targetAuthor = target?.author.orEmpty(), targetFloor = target?.floor ?: 0, content = content)
        val version = ++draftVersion
        _draftContent.value = content
        _draftFeedback.value = DraftFeedback.Saving
        savedStateHandle["replyDraftPending"] = content
        unsavedDrafts[key] = content
        DraftWrites.enqueue(DraftWrites.Destination(repo, owner.uid, key), immediate) {
            try {
                if (content.isBlank()) repo.deleteDraft(key, owner) else repo.saveDraft(item, owner)
                withContext(Dispatchers.Main.immediate) {
                    unsavedDrafts.remove(key, content)
                    if (version == draftVersion) {
                        savedStateHandle.remove<String>("replyDraftPending")
                        _draftFeedback.value =
                            if (content.isBlank()) DraftFeedback.Idle else DraftFeedback.Saved
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NgaDraft", "回复草稿保存失败", e)
                withContext(Dispatchers.Main.immediate) {
                    if (version == draftVersion) _draftFeedback.value = DraftFeedback.SaveFailed
                }
            }
        }
    }

    fun flushReplyDraft() {
        if (_draftFeedback.value == DraftFeedback.Saving || _draftFeedback.value == DraftFeedback.SaveFailed) {
            saveDraft(_draftContent.value, immediate = true)
        }
    }

    fun discardDraft() {
        saveDraft("", immediate = true)
    }

    fun toggleWatching() {
        viewModelScope.launch {
            val owner = session ?: return@launch
            if (!repo.isSessionCurrent(owner)) return@launch
            if (_watching.value) {
                repo.unwatchThread(tid, owner)
                _watching.value = false
            } else {
                repo.watchThread(
                    tid = tid,
                    title = _subject.value,
                    fid = threadFid,
                    replies = (_totalRows.value - 1).coerceAtLeast(0),
                    session = owner
                )
                _watching.value = true
            }
        }
    }

    fun jumpToFloor(floor: Int) {
        clearNotificationTarget()
        val normalized = floor.coerceIn(0, (_totalRows.value - 1).coerceAtLeast(0))
        exactFloorTarget = normalized
        startAtFirstFloor = false
        _targetFloor.value = normalized
        savedStateHandle["readingFloor"] = normalized
        load(pageForFloor(normalized, readerPageSize))
    }

    fun goToPage(page: Int) {
        clearNotificationTarget()
        val target = page.coerceIn(1, _totalPages.value.coerceAtLeast(1))
        exactFloorTarget = null
        startAtFirstFloor = true
        _targetFloor.value = firstFloorOfPage(target, readerPageSize)
        savedStateHandle["readingFloor"] = firstFloorOfPage(target, readerPageSize)
        load(target)
    }

    fun consumeTargetFloor() {
        clearNotificationTarget()
        exactFloorTarget = null
        startAtFirstFloor = false
        _targetFloor.value = null
    }

    private fun clearNotificationTarget() {
        pendingNotification = false
        _notificationTargetMissing.value = false
    }

    fun toggleOnlyAuthor() {
        if (cacheOnly) return
        clearNotificationTarget()
        _onlyAuthor.value = !_onlyAuthor.value
        exactFloorTarget = null
        startAtFirstFloor = true
        _targetFloor.value = 0
        load(1)
    }

    fun updateReadFloor(floor: Int) {
        if (cacheOnly || pendingNotification) return
        val confirmed = floor.coerceAtLeast(0)
        savedStateHandle["readingFloor"] = confirmed
        if (!_onlyAuthor.value) savedStateHandle["readingPage"] = pageForFloor(confirmed, readerPageSize)
        if (fromNotification) return
        val owner = session ?: return
        enqueueHistoryFloor(repo, tid, confirmed, owner)
    }

    private fun applyPageSize(size: Int) {
        if (size <= 0) return
        readerPageSize = size
        savedStateHandle["readingPageSize"] = size
    }

    /** Always inspect real cloud folders, including for legacy local-only bookmarks. */
    fun openFavoriteFolders() {
        if (_favoriteBusy.value) return
        if (_favoriteFolderUiState.value == FavoriteFolderUiState.Loading) return
        val owner = session ?: return
        if (owner.uid.isBlank()) {
            toggleLocalFavorite(owner)
            return
        }
        _favoriteError.value = null
        _favoriteFolderUiState.value = FavoriteFolderUiState.Loading
        val generation = ++favoriteFolderGeneration
        favoriteFolderJob = viewModelScope.launch {
            try {
                if (!repo.isSessionCurrent(owner)) return@launch
                val result = repo.loadServerFavoriteSelection(tid, owner)
                if (generation != favoriteFolderGeneration || !repo.isSessionCurrent(owner)) return@launch
                _favoriteFolderUiState.value = result.fold(
                    onSuccess = { FavoriteFolderUiState.Ready(it) },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        FavoriteFolderUiState.Error(error.message ?: "NGA 收藏文件夹读取失败")
                    }
                )
            } finally {
                if (generation == favoriteFolderGeneration && !repo.isSessionCurrent(owner)) {
                    _favoriteFolderUiState.value = FavoriteFolderUiState.Closed
                }
            }
        }
    }

    fun toggleFavorite() = openFavoriteFolders()

    fun dismissFavoriteFolders() {
        if (!_favoriteBusy.value) {
            favoriteFolderGeneration++
            favoriteFolderJob?.cancel()
            _favoriteFolderUiState.value = FavoriteFolderUiState.Closed
        }
    }

    fun addToFavoriteFolder(folderId: String) = mutateServerFavorite(folderId, add = true)

    fun createFavoriteFolderAndAdd() {
        if (_favoriteBusy.value) return
        val ready = _favoriteFolderUiState.value as? FavoriteFolderUiState.Ready ?: return
        val owner = session ?: return
        _favoriteBusy.value = true
        _favoriteError.value = null
        viewModelScope.launch {
            try {
                if (!repo.isSessionCurrent(owner)) return@launch
                val result = repo.createFavoriteFolderAndAdd(
                    tid, _subject.value, threadFid, threadAuthor, ready.selection, owner
                )
                if (!repo.isSessionCurrent(owner)) return@launch
                result.onSuccess { selection ->
                    _favoriteFolderUiState.value = FavoriteFolderUiState.Ready(selection)
                    _favorite.value = true
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    _favoriteError.value = error.message ?: "NGA 新建收藏夹结果未确认"
                    _favoriteFolderUiState.value = FavoriteFolderUiState.Error(
                        _favoriteError.value.orEmpty()
                    )
                }
            } finally {
                _favoriteBusy.value = false
                if (!repo.isSessionCurrent(owner)) _favoriteFolderUiState.value = FavoriteFolderUiState.Closed
            }
        }
    }

    fun removeFromFavoriteFolder(folderId: String) = mutateServerFavorite(folderId, add = false)

    fun removeLastFavoriteAndFolder(folderId: String, expectedFolderName: String) =
        mutateServerFavorite(folderId, add = false, expectedDeleteFolderName = expectedFolderName)

    fun retryFavorite() = openFavoriteFolders()

    fun dismissFavoriteError() { _favoriteError.value = null }

    private fun toggleLocalFavorite(owner: RequestPreferences) {
        _favoriteBusy.value = true
        viewModelScope.launch {
            try {
                if (!repo.isSessionCurrent(owner)) return@launch
                if (_favorite.value) repo.removeLocalFavorite(tid, owner)
                else repo.addLocalFavorite(tid, _subject.value, threadFid, threadAuthor, owner)
                if (repo.isSessionCurrent(owner)) _favorite.value = !_favorite.value
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (repo.isSessionCurrent(owner)) _favoriteError.value = error.message ?: "本地收藏操作失败"
            } finally {
                _favoriteBusy.value = false
            }
        }
    }

    private fun mutateServerFavorite(folderId: String, add: Boolean, expectedDeleteFolderName: String? = null) {
        if (_favoriteBusy.value) return
        val ready = _favoriteFolderUiState.value as? FavoriteFolderUiState.Ready ?: return
        val selection = ready.selection
        val owner = session ?: return
        _favoriteBusy.value = true
        _favoriteError.value = null
        viewModelScope.launch {
            try {
                if (!repo.isSessionCurrent(owner)) return@launch
                val result = when {
                    add -> repo.addFavorite(tid, _subject.value, threadFid, threadAuthor, folderId, selection, owner)
                    expectedDeleteFolderName != null -> {
                        val folder = selection.folders.singleOrNull { it.id == folderId }
                        if (folder?.name != expectedDeleteFolderName)
                            Result.failure(IllegalStateException("收藏文件夹名称已变化，请重新读取后确认"))
                        else repo.removeLastFavoriteAndFolder(
                            tid, folderId, expectedDeleteFolderName, selection, owner
                        )
                    }
                    else -> repo.removeFavorite(tid, folderId, selection, owner)
                }
                if (!repo.isSessionCurrent(owner)) return@launch
                result.onSuccess { confirmed ->
                    _favoriteFolderUiState.value = FavoriteFolderUiState.Ready(confirmed)
                    _favorite.value = confirmed.hasLocalCopy || confirmed.selectedIds.isNotEmpty()
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    _favoriteError.value = error.message ?: "NGA 收藏操作未确认，请重新查看文件夹"
                    _favoriteFolderUiState.value = FavoriteFolderUiState.Error(
                        _favoriteError.value.orEmpty()
                    )
                }
            } finally {
                _favoriteBusy.value = false
                if (!repo.isSessionCurrent(owner)) _favoriteFolderUiState.value = FavoriteFolderUiState.Closed
            }
        }
    }

    fun nextPage() = goToPage(_page.value + 1)
    fun prevPage() = goToPage(_page.value - 1)

    private companion object {
        // History writes must outlive an immediately popped reader. Each owner/thread
        // has one ordered chain, so an older floor cannot finish after a newer one.
        val historyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val historyWriteLock = Any()
        val pendingHistoryWrites = mutableMapOf<Pair<String, String>, Job>()

        suspend fun awaitPendingHistoryFloor(ownerUid: String, tid: String) {
            val key = ownerUid to tid
            while (true) {
                val pending = synchronized(historyWriteLock) { pendingHistoryWrites[key] }
                    ?: return
                pending.join()
                // A newer write may have been enqueued while we awaited this one.
                val next = synchronized(historyWriteLock) { pendingHistoryWrites[key] }
                if (next == null || next === pending) return
            }
        }

        fun enqueueHistoryFloor(
            repo: NgaRepository, tid: String, floor: Int, owner: RequestPreferences
        ) {
            val key = owner.uid to tid
            synchronized(historyWriteLock) {
                val previous = pendingHistoryWrites[key]
                val job = historyScope.launch(start = CoroutineStart.LAZY) {
                    previous?.join()
                    try {
                        repo.updateHistoryFloor(tid, floor, owner)
                    } catch (_: CancellationException) {
                        // A switched account/revision must not write into an old session.
                    } catch (e: Exception) {
                        Log.w("NgaHistory", "阅读楼层保存失败", e)
                    }
                }
                pendingHistoryWrites[key] = job
                job.invokeOnCompletion {
                    synchronized(historyWriteLock) {
                        if (pendingHistoryWrites[key] === job) pendingHistoryWrites.remove(key)
                    }
                }
                job.start()
            }
        }
    }
}

internal fun Post.renderKey(): String = pid.ifBlank { "floor-$lou" }

/** Page-local lookup handles forward references. Older PIDs already have a keyed render entry. */
internal suspend fun prepareRenderData(
    posts: List<Post>,
    users: Map<String, String>,
    previous: Map<String, PostRenderData> = emptyMap()
): Map<String, PostRenderData> = withContext(Dispatchers.Default) {
    val targets = buildMap {
        for (post in posts) {
            if (post.pid.isNotBlank()) put(post.pid, PostReplyTarget(post.author, post.lou))
        }
    }
    val resolve: (String) -> PostReplyTarget? = { pid -> targets[pid] ?: previous[pid]?.replyTarget }
    // Only share results within this page, which has one user map and one reply context.
    val signatures = mutableMapOf<String, List<PostBlock>>()
    fun visibleBlocks(text: String): List<PostBlock> {
        val blocks = PostContentParser.parse(text, users, resolve)
        if (blocks.none { it is PostBlock.Text && it.text.isBlank() }) return blocks
        // RenderBlock never draws standalone whitespace. Skip its composition on every scroll.
        return blocks.filterNot { it is PostBlock.Text && it.text.isBlank() }
    }
    posts.associateBy({ it.renderKey() }) { post ->
        ensureActive()
        PostRenderData(
            body = visibleBlocks(post.content),
            signature = if (post.signature.isBlank()) emptyList()
                else signatures.getOrPut(post.signature) { visibleBlocks(post.signature) },
            comments = post.comments.map { visibleBlocks(it.content) },
            replyTarget = targets[post.pid]
        )
    }
}
