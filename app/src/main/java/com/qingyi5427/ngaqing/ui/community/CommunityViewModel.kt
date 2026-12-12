package com.qingyi5427.ngaqing.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.local.WatchedThreadEntity
import com.qingyi5427.ngaqing.data.model.CommunityItem
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import javax.inject.Inject

sealed interface CommunityState {
    data object Loading : CommunityState
    data class Content(
        val items: List<CommunityItem>,
        val refreshing: Boolean = false,
        val refreshFailed: Boolean = false
    ) : CommunityState
    data class Error(val message: String) : CommunityState
}

enum class CommunityTab { NOTIFICATIONS, MESSAGES, WATCHING }

internal data class MessageDetail(
    val id: String,
    val title: String,
    val items: List<CommunityItem> = emptyList(),
    val nextPage: Int = 1,
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class CommunityViewModel @Inject constructor(
    private val repo: NgaRepository
) : ViewModel() {
    private val _tab = MutableStateFlow(CommunityTab.NOTIFICATIONS)
    val tab: StateFlow<CommunityTab> = _tab.asStateFlow()
    private val _state = MutableStateFlow<CommunityState>(CommunityState.Loading)
    val state: StateFlow<CommunityState> = _state.asStateFlow()
    private val _detail = MutableStateFlow<MessageDetail?>(null)
    internal val detail = _detail.asStateFlow()
    private var detailJob: Job? = null
    val watched = repo.watchedThreads().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )
    private var requestJob: Job? = null
    private val readDuringRefresh = mutableSetOf<String>()
    private var generation = 0L
    private var session: RequestPreferences? = null

    init {
        viewModelScope.launch { session = repo.captureSession() }
        refresh()
    }

    fun select(tab: CommunityTab) {
        if (_tab.value == tab) return
        closeMessage()
        requestJob?.cancel()
        requestJob = null
        generation++
        _state.value = CommunityState.Loading
        _tab.value = tab
        if (tab != CommunityTab.WATCHING) refresh()
    }

    fun refresh() {
        if (_tab.value == CommunityTab.WATCHING || requestJob?.isActive == true) return
        val request = ++generation
        val selectedTab = _tab.value
        readDuringRefresh.clear()
        val previous = (_state.value as? CommunityState.Content)?.takeIf { it.items.isNotEmpty() }
        _state.value = previous?.copy(refreshing = true, refreshFailed = false) ?: CommunityState.Loading
        requestJob = viewModelScope.launch {
            val result = if (selectedTab == CommunityTab.NOTIFICATIONS) {
                repo.notifications()
            } else {
                repo.privateMessages()
            }
            if (request != generation) return@launch
            _state.value = result.fold(
                onSuccess = { items ->
                    // The read action can complete after the repository took its snapshot.
                    CommunityState.Content(if (readDuringRefresh.isEmpty()) items else items.map {
                        if (it.id in readDuringRefresh) it.copy(unread = false) else it
                    })
                },
                onFailure = {
                    (_state.value as? CommunityState.Content)?.copy(refreshing = false, refreshFailed = true)
                        ?: CommunityState.Error(it.message ?: "加载失败")
                }
            )
        }
    }

    fun markRead(item: CommunityItem) {
        val owner = session ?: return
        val content = _state.value as? CommunityState.Content ?: return
        if (_tab.value != CommunityTab.NOTIFICATIONS || !item.unread) return
        if (content.refreshing) readDuringRefresh.add(item.id)
        _state.value = content.copy(items = content.items.map { if (it.id == item.id) it.copy(unread = false) else it })
        viewModelScope.launch { repo.markNotificationRead(item.id, owner) }
    }

    fun openMessage(item: CommunityItem, fromNotification: Boolean) {
        val id = if (fromNotification) item.tid else item.id
        if (id.isBlank()) return
        closeMessage()
        _detail.value = MessageDetail(id, item.title)
        loadMessagePage()
        if (fromNotification) markRead(item)
    }

    fun loadMessagePage() {
        val current = _detail.value ?: return
        if (current.loading || !current.hasMore) return
        val pending = current.copy(loading = true, error = null)
        _detail.value = pending
        detailJob = viewModelScope.launch {
            val result = repo.privateMessage(current.id, current.nextPage)
            if (_detail.value !== pending) return@launch
            _detail.value = result.fold(
                onSuccess = { page ->
                    val merged = (current.items + page.items).distinctBy { it.id }.sortedBy { it.createdAt }
                    current.copy(items = merged, nextPage = current.nextPage + 1,
                        hasMore = page.hasNext && merged.size > current.items.size)
                },
                onFailure = { current.copy(error = it.message ?: "私信读取失败") }
            )
        }
    }

    fun closeMessage() {
        detailJob?.cancel()
        _detail.value = null
    }

    fun unwatch(item: WatchedThreadEntity) {
        viewModelScope.launch { session?.let { repo.unwatchThread(item.tid, it) } }
    }
}
