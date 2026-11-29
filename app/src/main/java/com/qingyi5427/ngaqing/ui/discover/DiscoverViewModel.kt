package com.qingyi5427.ngaqing.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DiscoverState {
    data object Loading : DiscoverState
    data class Ready(
        val boards: List<Board>,
        val discussionBoard: Board?,
        val discussions: List<ThreadItem>,
        val discussionError: String? = null,
        val boardError: String? = null,
        val fromCache: Boolean = false,
        val cachedAt: Long = 0L,
        val discussionLoading: Boolean = false
    ) : DiscoverState
    data class Error(val message: String) : DiscoverState
}

@HiltViewModel
class DiscoverViewModel @Inject constructor(private val repo: NgaRepository) : ViewModel() {
    val history: StateFlow<List<HistoryEntity>> = repo.history()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favoriteBoards: StateFlow<List<Board>> = repo.favoriteBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(DiscoverState.Ready(emptyList(), null, emptyList()))
    val state: StateFlow<DiscoverState> = _state.asStateFlow()
    private var refreshJob: Job? = null

    init { refresh() }

    fun refresh() {
        refreshJob?.cancel()
        val previous = _state.value
        _state.value = previous.copy(discussionLoading = true, discussionError = null, boardError = null)
        refreshJob = viewModelScope.launch {
            val cachedBoards = load { flattenBoards(repo.cachedCategory()) }.getOrDefault(emptyList())
            if (cachedBoards.isNotEmpty() && previous.boards.isEmpty()) {
                _state.value = _state.value.copy(boards = cachedBoards)
            }
            val directory = load {
                flattenBoards(repo.getCategory().getOrThrow()).also {
                    check(it.isNotEmpty()) { "目前没有可显示的版块" }
                }
            }
            val boards = directory.getOrElse { previous.boards.ifEmpty { cachedBoards } }
            val savedBoards = load { repo.favoriteBoards().first() }.getOrDefault(emptyList())
            val active = savedBoards.firstOrNull { favorite -> boards.any { sameBoard(it, favorite) } }
                ?: boards.firstOrNull() ?: savedBoards.firstOrNull()
            val sameDiscussion = active != null && previous.discussionBoard?.let { sameBoard(it, active) } == true
            val current = DiscoverState.Ready(
                boards, active, previous.discussions.takeIf { sameDiscussion }.orEmpty(),
                boardError = directory.exceptionOrNull()?.let { it.message ?: "版块加载失败" },
                fromCache = sameDiscussion && previous.fromCache,
                cachedAt = previous.cachedAt.takeIf { sameDiscussion } ?: 0L,
                discussionLoading = active != null
            )
            _state.value = current
            if (active == null) return@launch
            load { repo.getThreads(active.fid, active.stid, 1) }.fold(
                onSuccess = { page ->
                    _state.value = if (page.error == null) current.copy(
                        discussions = page.threads, fromCache = page.fromCache,
                        cachedAt = page.cachedAt, discussionLoading = false
                    ) else current.copy(discussionError = page.error, discussionLoading = false)
                },
                onFailure = { error ->
                    _state.value = current.copy(
                        discussionError = error.message ?: "讨论加载失败", discussionLoading = false
                    )
                }
            )
        }
    }

    private fun sameBoard(first: Board, second: Board): Boolean =
        first.fid == second.fid && first.stid == second.stid

    private fun flattenBoards(groups: List<BoardGroup>): List<Board> =
        groups.flatMap { listOfNotNull(it.parent) + it.children }.distinctBy { it.fid to it.stid }

    private suspend fun <T> load(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}
