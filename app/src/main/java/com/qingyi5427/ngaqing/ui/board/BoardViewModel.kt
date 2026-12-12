package com.qingyi5427.ngaqing.ui.board

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.model.BoardGroup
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

sealed interface BoardUiState {
    data object Loading : BoardUiState
    data class Success(val groups: List<BoardGroup>, val refreshFailed: Boolean = false) : BoardUiState
    data class Error(val raw: String?, val msg: String) : BoardUiState
}

@HiltViewModel
class BoardViewModel @Inject constructor(
    private val repo: NgaRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow<BoardUiState>(BoardUiState.Loading)
    val uiState: StateFlow<BoardUiState> = _uiState.asStateFlow()
    val favoriteBoards = repo.favoriteBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    private var loadJob: Job? = null
    private var generation = 0L
    private var session: RequestPreferences? = null

    val initialScrollIndex: Int get() = savedStateHandle[SCROLL_INDEX] ?: 0
    val initialScrollOffset: Int get() = savedStateHandle[SCROLL_OFFSET] ?: 0

    init {
        viewModelScope.launch { session = repo.captureSession() }
        load()
    }

    fun load(showLoading: Boolean = true) {
        loadJob?.cancel()
        val request = ++generation
        _isRefreshing.value = !showLoading
        if (showLoading) _uiState.value = BoardUiState.Loading
        loadJob = viewModelScope.launch {
            if (showLoading) {
                val saved = repo.cachedCategory()
                if (saved.isNotEmpty() && request == generation) {
                    _uiState.value = BoardUiState.Success(saved)
                    _isRefreshing.value = true
                }
            }
            repo.fetchCategory()
                .onSuccess { groups ->
                    if (request != generation) return@onSuccess
                    if (groups.isEmpty()) {
                        showFailure("暂无可显示的版块")
                    } else {
                        _uiState.value = BoardUiState.Success(groups)
                    }
                    _isRefreshing.value = false
                }
                .onFailure { e ->
                    if (request != generation) return@onFailure
                    showFailure(e.message ?: "加载失败")
                    _isRefreshing.value = false
                }
        }
    }

    private fun showFailure(message: String) {
        val previous = _uiState.value as? BoardUiState.Success
        _uiState.value = previous?.copy(refreshFailed = true) ?: BoardUiState.Error(null, message)
    }

    fun refresh() {
        if (!_isRefreshing.value) load(showLoading = false)
    }

    fun saveScrollPosition(index: Int, offset: Int) {
        savedStateHandle[SCROLL_INDEX] = index.coerceAtLeast(0)
        savedStateHandle[SCROLL_OFFSET] = offset.coerceAtLeast(0)
    }

    fun reorderFavoriteBoards(boards: List<Board>) {
        viewModelScope.launch {
            session?.let { repo.reorderFavoriteBoards(boards, it) }
        }
    }

    private companion object {
        const val SCROLL_INDEX = "board_scroll_index"
        const val SCROLL_OFFSET = "board_scroll_offset"
    }
}

internal fun boardIdentityKey(fid: String, stid: String?): String =
    stid?.takeIf { it.isNotBlank() }?.let { "stid:$it" } ?: "fid:$fid"

internal fun favoriteBoardKey(board: Board): String = boardIdentityKey(board.fid, board.stid)

internal fun moveFavoriteBoard(
    boards: List<Board>,
    draggedKey: String,
    targetKey: String
): List<Board> {
    val from = boards.indexOfFirst { favoriteBoardKey(it) == draggedKey }
    val to = boards.indexOfFirst { favoriteBoardKey(it) == targetKey }
    if (from < 0 || to < 0 || from == to) return boards
    return boards.toMutableList().apply {
        add(to, removeAt(from))
    }
}
