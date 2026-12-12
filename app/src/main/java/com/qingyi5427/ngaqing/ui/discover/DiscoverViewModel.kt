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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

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
    val history: StateFlow<List<HistoryEntity>> = repo.latestHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    // The board selector needs the first real Room emission. Do not mistake
    // the UI's initial empty list for a user with no favorite boards.
    private val savedBoardsFlow = repo.favoriteBoards().catch { emit(emptyList()) }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, 0), replay = 1)
    val favoriteBoards: StateFlow<List<Board>> = savedBoardsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _state = MutableStateFlow(DiscoverState.Ready(emptyList(), null, emptyList()))
    val state: StateFlow<DiscoverState> = _state.asStateFlow()
    private var refreshJob: Job? = null

    init { refresh() }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        val previous = _state.value
        _state.value = previous.copy(discussionLoading = true, discussionError = null, boardError = null)
        refreshJob = viewModelScope.launch {
            val directory = async {
                load {
                    flattenBoards(repo.fetchCategory().getOrThrow()).also {
                        check(it.isNotEmpty()) { "目前没有可显示的版块" }
                    }
                }.onSuccess { boards ->
                    ensureActive()
                    _state.value = _state.value.copy(boards = boards)
                }
            }
            val favorites = async { savedBoardsFlow.first() }
            val cached = if (previous.boards.isEmpty()) async<List<Board>> {
                load { flattenBoards(repo.cachedCategory()) }.getOrDefault(emptyList())
            } else null

            // Resolve the directory independently of the Room favorites query. A fresh
            // directory supersedes a slow disk read, but a failed request never does.
            if (cached != null) {
                select<Unit> {
                    directory.onAwait { result ->
                        if (result.isSuccess) cached.cancel()
                        else _state.value = _state.value.copy(boards = cached.await())
                    }
                    cached.onAwait { boards ->
                        if (!directory.isCompleted || directory.await().isFailure) {
                            _state.value = _state.value.copy(boards = boards)
                        }
                    }
                }
            }
            val saved = favorites.await()
            fun selectBoard(boards: List<Board>) =
                saved.firstOrNull { favorite -> boards.any { sameBoard(it, favorite) } }
                    ?: boards.firstOrNull() ?: saved.firstOrNull()

            // Never start work for a superseded board if the directory finished first.
            val local = if (directory.isCompleted) null else selectBoard(_state.value.boards)
            val earlyPage = local?.let { board -> async { loadDiscussions(board) } }
            val result = directory.await()
            val boards = result.getOrDefault(_state.value.boards)
            val active = selectBoard(boards)
            val reuse = active != null && local != null && sameBoard(local, active)
            if (!reuse) earlyPage?.cancel()
            val current = _state.value
            val sameDiscussion = active != null && current.discussionBoard?.let { sameBoard(it, active) } == true
            _state.value = current.copy(
                boards = boards, discussionBoard = active,
                discussions = current.discussions.takeIf { sameDiscussion }.orEmpty(),
                boardError = result.exceptionOrNull()?.let {
                    if (boards.isNotEmpty()) "版块目录未更新，已保留原列表" else it.message ?: "版块加载失败"
                },
                fromCache = sameDiscussion && current.fromCache,
                cachedAt = current.cachedAt.takeIf { sameDiscussion } ?: 0L,
                discussionError = current.discussionError.takeIf { sameDiscussion },
                discussionLoading = active != null && (!reuse || current.discussionLoading)
            )
            if (active == null) return@launch
            if (reuse && earlyPage != null) earlyPage.await() else loadDiscussions(active)
        }
    }

    private suspend fun loadDiscussions(board: Board) = coroutineScope {
        val previous = _state.value
        if (previous.discussionBoard?.let { sameBoard(it, board) } != true) {
            _state.value = previous.copy(discussionBoard = board, discussions = emptyList(),
                discussionError = null, fromCache = false, cachedAt = 0L)
        }
        // Issue the network request immediately. Only publish a disk preview while
        // waiting for it, never over a successful response (including an empty page).
        val request = async { load { repo.getThreads(board.fid, board.stid, 1) } }
        val preview = if (_state.value.discussions.isEmpty()) launch {
            val cached = load { repo.cachedDiscussions(board) }.getOrNull() ?: return@launch
            ensureActive()
            _state.value = _state.value.copy(discussionBoard = board, discussions = cached.threads,
                fromCache = true, cachedAt = cached.cachedAt)
        } else null
        val result = request.await()
        ensureActive()
        val page = result.getOrNull()
        if (page != null && page.error == null) {
            preview?.cancel()
            _state.value = _state.value.copy(discussionBoard = board, discussions = page.threads,
                fromCache = page.fromCache, cachedAt = page.cachedAt, discussionLoading = false)
        } else {
            preview?.join()
            ensureActive()
            _state.value = _state.value.copy(discussionBoard = board,
                discussionError = page?.error ?: result.exceptionOrNull()?.message ?: "讨论加载失败",
                discussionLoading = false)
        }
    }

    private fun sameBoard(first: Board, second: Board): Boolean =
        first.fid == second.fid && first.stid == second.stid

    private fun flattenBoards(groups: List<BoardGroup>): List<Board> = buildList {
        val seen = HashSet<Pair<String, String?>>()
        fun addBoard(board: Board) {
            if (seen.add(board.fid to board.stid)) add(board)
        }
        groups.forEach { group ->
            group.parent?.let(::addBoard)
            group.children.forEach(::addBoard)
        }
    }

    private suspend fun <T> load(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}
