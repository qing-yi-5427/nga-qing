package com.qingyi5427.ngaqing.ui.thread

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import javax.inject.Inject

sealed interface ThreadUiState {
    data object Loading : ThreadUiState
    @Immutable
    data class Success(
        val threads: List<ThreadItem>,
        val subBoards: List<Board>,
        val page: Int,           // 当前已加载到的最后一页
        val totalPages: Int,
        val recommendedOnly: Boolean,
        val fromCache: Boolean = false,
        val isLoadingMore: Boolean = false,  // 是否正在加载下一页
        val loadError: String? = null,       // 加载下一页时的瞬时错误
        val refreshError: String? = null,
        val pageSize: Int = 30
    ) : ThreadUiState
    data class Error(val raw: String, val msg: String) : ThreadUiState
}

enum class ThreadSort { LAST_REPLY, POST_DATE }

@HiltViewModel
class ThreadListViewModel @Inject constructor(
    private val repo: NgaRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    val fid: String = savedStateHandle.get<String>("fid") ?: ""
    val stid: String? = savedStateHandle.get<String>("stid")
    val name: String = savedStateHandle.get<String>("name") ?: ""

    private val _page = MutableStateFlow(1)
    val page: StateFlow<Int> = _page.asStateFlow()

    private val _totalPages = MutableStateFlow(1)
    val totalPages: StateFlow<Int> = _totalPages.asStateFlow()

    private val _onlyAuthor = MutableStateFlow<String?>(null)
    val onlyAuthor: StateFlow<String?> = _onlyAuthor.asStateFlow()

    private val _recommendedOnly = MutableStateFlow(false)
    val recommendedOnly: StateFlow<Boolean> = _recommendedOnly.asStateFlow()
    private val _subBoards = MutableStateFlow<List<Board>>(emptyList())
    val subBoards: StateFlow<List<Board>> = _subBoards.asStateFlow()
    private val _sort = MutableStateFlow(ThreadSort.LAST_REPLY)
    val sort: StateFlow<ThreadSort> = _sort.asStateFlow()
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    private val _isFavoriteBoard = MutableStateFlow(false)
    val isFavoriteBoard: StateFlow<Boolean> = _isFavoriteBoard.asStateFlow()
    private val _headerHiddenFraction = MutableStateFlow(
        (savedStateHandle.get<Float>(HEADER_HIDDEN_FRACTION)
            ?: if (savedStateHandle.get<Boolean>(LEGACY_HEADER_VISIBLE) == false) 1f else 0f)
            .coerceIn(0f, 1f)
    )
    /** How far the full-height header has moved offscreen; shared by both reading panes. */
    val headerHiddenFraction: StateFlow<Float> = _headerHiddenFraction.asStateFlow()
    val initialScrollIndex: Int get() = savedStateHandle[SCROLL_INDEX] ?: 0
    val initialScrollOffset: Int get() = savedStateHandle[SCROLL_OFFSET] ?: 0
    val visitedTids = repo.visitedTids()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _uiState = MutableStateFlow<ThreadUiState>(ThreadUiState.Loading)
    val uiState: StateFlow<ThreadUiState> = _uiState.asStateFlow()
    private var fetchJob: Job? = null
    private var fetchGeneration = 0L
    private var reconcileBoundaryAfterRefresh = false
    private var session: RequestPreferences? = null
    private var favoriteBusy = false

    init {
        viewModelScope.launch {
            val owner = repo.captureSession()
            session = owner
            _isFavoriteBoard.value = repo.isFavoriteBoard(fid, stid, owner)
        }
        loadInitial()
    }

    /** 加载第一页并清空已累积的列表（进入版块、切换只看楼主时调用）。 */
    fun loadInitial() {
        _page.value = 1
        _totalPages.value = 1
        _isRefreshing.value = false
        _uiState.value = ThreadUiState.Loading
        reconcileBoundaryAfterRefresh = false
        fetch(1, null)
    }

    fun refresh() {
        if (_isRefreshing.value) return
        val state = _uiState.value
        if (state is ThreadUiState.Error) {
            loadInitial()
            return
        }
        val current = state as? ThreadUiState.Success ?: return
        _isRefreshing.value = true
        val retained = current.copy(isLoadingMore = false, refreshError = null)
        _uiState.value = retained
        fetch(1, retained, refreshing = true)
    }

    /** 追加加载下一页（列表滚到底部时调用）。 */
    fun loadMore() = append(retry = false)

    fun retryMore() = append(retry = true)

    private fun append(retry: Boolean) {
        val cur = _uiState.value
        if (cur !is ThreadUiState.Success) return
        if (cur.isLoadingMore || _isRefreshing.value || (!retry && cur.loadError != null)) return
        if (cur.page >= cur.totalPages) return
        _uiState.value = cur.copy(isLoadingMore = true, loadError = null)
        fetch(cur.page + 1, cur)
    }

    private fun fetch(page: Int, base: ThreadUiState.Success?, refreshing: Boolean = false) {
        fetchJob?.cancel()
        val generation = ++fetchGeneration
        val authorId = _onlyAuthor.value
        val recommendedOnly = _recommendedOnly.value
        val sortByPostDate = _sort.value == ThreadSort.POST_DATE
        val boundaryPage = base?.page?.takeIf { !refreshing && reconcileBoundaryAfterRefresh }
        fetchJob = viewModelScope.launch {
            val owner = repo.captureSession()
            suspend fun request(requestedPage: Int) = repo.getThreads(
                fid = fid,
                stid = stid,
                page = requestedPage,
                authorId = authorId,
                recommendedOnly = recommendedOnly,
                sortByPostDate = sortByPostDate
            )
            // New or deleted first-page rows can move the next unseen topics
            // into the old final page. Recheck only that boundary on demand.
            val boundary = boundaryPage?.let { request(it) }
            if (generation != fetchGeneration) return@launch
            if (!repo.isSessionCurrent(owner)) {
                loadInitial()
                return@launch
            }
            if (boundary != null && (boundary.error != null || boundary.fromCache)) {
                _uiState.value = base.copy(
                    isLoadingMore = false,
                    loadError = boundary.error ?: "网络不可用，重试以继续加载"
                )
                return@launch
            }
            val result = request(page)
            if (generation != fetchGeneration) return@launch
            if (!repo.isSessionCurrent(owner)) {
                loadInitial()
                return@launch
            }
            if (refreshing && base != null && (result.error != null || result.fromCache)) {
                _uiState.value = base.copy(refreshError = "刷新失败，已保留当前主题")
                _isRefreshing.value = false
                return@launch
            }
            if (result.error != null) {
                _isRefreshing.value = false
                if (page == 1) {
                    _uiState.value = ThreadUiState.Error(result.raw, result.error)
                } else {
                    // 保留已加载内容，仅提示本次加载失败，允许重试
                    val cur = _uiState.value
                    if (cur is ThreadUiState.Success) {
                        _uiState.value = cur.copy(isLoadingMore = false, loadError = result.error)
                    }
                }
                return@launch
            }
            val loadedPage = if (refreshing) base?.page ?: page else page
            val pageSize = result.pageSize.takeIf { it > 0 } ?: base?.pageSize ?: 30
            val tp = ((result.totalRows + pageSize.toLong() - 1) / pageSize).toInt()
                .coerceAtLeast(loadedPage)
            // Page one is authoritative until pagination begins. When deeper in the
            // list retain displaced rows so the visible item keeps its anchor.
            val retainPages = refreshing && loadedPage > 1
            val combined = when {
                retainPages -> result.threads + base?.threads.orEmpty()
                page == 1 -> result.threads
                else -> base?.threads.orEmpty() + boundary?.threads.orEmpty() + result.threads
            }.filter { it.tid.isNotBlank() }.distinctBy { it.tid }
            if (page == 1) _subBoards.value = result.subBoards
            _page.value = loadedPage
            _totalPages.value = tp
            _uiState.value = ThreadUiState.Success(
                threads = combined,
                subBoards = if (page == 1) result.subBoards else base?.subBoards.orEmpty(),
                page = loadedPage,
                totalPages = tp,
                recommendedOnly = recommendedOnly,
                pageSize = pageSize,
                fromCache = result.fromCache || ((page > 1 || retainPages) && base?.fromCache == true),
                isLoadingMore = false,
                loadError = null
            )
            if (refreshing && loadedPage > 1) reconcileBoundaryAfterRefresh = true
            if (boundary != null && !result.fromCache) reconcileBoundaryAfterRefresh = false
            _isRefreshing.value = false
        }
    }

    fun setOnlyAuthor(authorId: String?) {
        _onlyAuthor.value = authorId
        loadInitial()
    }

    fun setRecommendedOnly(enabled: Boolean) {
        if (_recommendedOnly.value == enabled) return
        _recommendedOnly.value = enabled
        loadInitial()
    }

    fun setSort(value: ThreadSort) {
        if (!_recommendedOnly.value && _sort.value == value) return
        // Leaving highlights and selecting a sort is one user action and one first-page request.
        _recommendedOnly.value = false
        _sort.value = value
        loadInitial()
    }

    fun saveScrollPosition(index: Int, offset: Int) {
        savedStateHandle[SCROLL_INDEX] = index.coerceAtLeast(0)
        savedStateHandle[SCROLL_OFFSET] = offset.coerceAtLeast(0)
    }

    fun resetScrollPosition() {
        saveScrollPosition(0, 0)
        setHeaderHiddenFraction(0f)
    }

    fun setHeaderHiddenFraction(fraction: Float) {
        val normalized = fraction.coerceIn(0f, 1f)
        if (_headerHiddenFraction.value == normalized) return
        _headerHiddenFraction.value = normalized
        savedStateHandle[HEADER_HIDDEN_FRACTION] = normalized
    }

    fun toggleFavoriteBoard() {
        if (favoriteBusy) return
        val owner = session ?: return
        favoriteBusy = true
        viewModelScope.launch {
            try {
                if (!repo.isSessionCurrent(owner)) return@launch
                if (_isFavoriteBoard.value) {
                    repo.removeFavoriteBoard(fid, stid, owner)
                    _isFavoriteBoard.value = false
                } else {
                    repo.addFavoriteBoard(fid, stid, name, session = owner)
                    _isFavoriteBoard.value = true
                }
            } finally {
                favoriteBusy = false
            }
        }
    }

    fun dismissRefreshError() {
        val current = _uiState.value as? ThreadUiState.Success ?: return
        if (current.refreshError != null) _uiState.value = current.copy(refreshError = null)
    }

    private companion object {
        const val SCROLL_INDEX = "thread_scroll_index"
        const val SCROLL_OFFSET = "thread_scroll_offset"
        const val HEADER_HIDDEN_FRACTION = "thread_header_hidden_fraction"
        const val LEGACY_HEADER_VISIBLE = "thread_header_visible"
    }
}
