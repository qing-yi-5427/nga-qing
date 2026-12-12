package com.qingyi5427.ngaqing.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.model.ThreadPage
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

sealed interface SearchUiState {
    data object Empty : SearchUiState
    data object Loading : SearchUiState
    data class Success(
        val threads: List<ThreadItem>,
        val fromCache: Boolean = false,
        val page: Int = 1,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
        val moreError: String? = null
    ) : SearchUiState
    data class Error(val raw: String, val msg: String) : SearchUiState
}

internal sealed interface BoardDirectoryState {
    data object Loading : BoardDirectoryState
    data class Ready(val groups: List<BoardGroup>) : BoardDirectoryState
    data object Unavailable : BoardDirectoryState
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repo: NgaRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Empty)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()
    private val _boardDirectory = MutableStateFlow<BoardDirectoryState>(BoardDirectoryState.Loading)
    internal val boardDirectory = _boardDirectory.asStateFlow()
    private var directoryJob: Job? = null
    private var searchJob: Job? = null
    private var generation = 0L
    private data class Query(val key: String, val fid: String?, val stid: String?)
    private var submitted: Query? = null

    fun loadBoardDirectory() {
        if (_boardDirectory.value is BoardDirectoryState.Ready || directoryJob?.isActive == true) return
        _boardDirectory.value = BoardDirectoryState.Loading
        directoryJob = viewModelScope.launch {
            try {
                val groups = repo.cachedCategory().ifEmpty { repo.fetchCategory().getOrThrow() }
                _boardDirectory.value = if (groups.isEmpty()) BoardDirectoryState.Unavailable
                    else BoardDirectoryState.Ready(groups)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _boardDirectory.value = BoardDirectoryState.Unavailable
            }
        }
    }

    fun onQueryEdited(text: String) {
        val active = submitted ?: return
        if (text.trim() != active.key) search("")
    }

    fun search(key: String, fid: String? = null, stid: String? = null) {
        val k = key.trim()
        val query = Query(k, fid, stid)
        if (_uiState.value == SearchUiState.Loading && submitted == query) return
        searchJob?.cancel()
        val request = ++generation
        if (k.isBlank()) {
            submitted = null
            _uiState.value = SearchUiState.Empty
            return
        }
        submitted = query
        _uiState.value = SearchUiState.Loading
        searchJob = viewModelScope.launch {
            val result = repo.search(query.key, query.fid, query.stid)
            if (request != generation) return@launch
            if (result.error != null) {
                _uiState.value = SearchUiState.Error(result.raw, result.error)
            } else {
                _uiState.value = mergeSearchPage(null, result)
            }
        }
    }

    fun retry() {
        submitted?.let { search(it.key, it.fid, it.stid) }
    }

    fun loadMore() {
        val current = _uiState.value as? SearchUiState.Success ?: return
        val query = submitted ?: return
        if (!current.hasMore || current.loadingMore) return
        val request = generation
        _uiState.value = current.copy(loadingMore = true, moreError = null)
        searchJob = viewModelScope.launch {
            val result = repo.search(query.key, query.fid, query.stid, current.page + 1)
            if (request != generation) return@launch
            _uiState.value = if (result.error == null) {
                mergeSearchPage(current, result)
            } else current.copy(moreError = result.error)
        }
    }
}

internal fun matchBoards(groups: List<BoardGroup>, query: String): List<Board> {
    val key = query.trim()
    if (key.isEmpty()) return emptyList()
    return groups.asSequence()
        .flatMap { (listOfNotNull(it.parent) + it.children).asSequence() }
        .filter { it.name.contains(key, ignoreCase = true) || it.fid == key || it.stid == key }
        .distinctBy { it.stid?.let { id -> "stid:$id" } ?: "fid:${it.fid}" }
        .sortedByDescending { it.name.startsWith(key, ignoreCase = true) }
        .toList()
}

internal fun mergeSearchPage(previous: SearchUiState.Success?, result: ThreadPage): SearchUiState.Success {
    val page = (previous?.page ?: 0) + 1
    val threads = (previous?.threads.orEmpty() + result.threads)
        .filter { it.tid.isNotBlank() }.distinctBy { it.tid }
    val addedResults = threads.size > (previous?.threads?.size ?: 0)
    val pageSize = result.pageSize.takeIf { it > 0 } ?: 35
    val hasMore = addedResults && if (result.totalRows > 0) {
        page.toLong() * pageSize < result.totalRows
    } else {
        result.threads.size >= pageSize
    }
    return SearchUiState.Success(threads, previous?.fromCache == true || result.fromCache, page, hasMore)
}
