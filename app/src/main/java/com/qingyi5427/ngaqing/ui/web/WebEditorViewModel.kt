package com.qingyi5427.ngaqing.ui.web

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import javax.inject.Inject

@HiltViewModel
class WebEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val loginHelper: LoginHelper
) : ViewModel() {
    val url: String = savedStateHandle["url"] ?: ""
    val title: String = savedStateHandle["title"] ?: "高级编辑"
    internal val replyTarget = ReplyEditorTarget.from(url)

    private val _cookiesReady = MutableStateFlow(false)
    val cookiesReady = _cookiesReady.asStateFlow()
    private val _syncFailed = MutableStateFlow(false)
    val syncFailed = _syncFailed.asStateFlow()
    private var syncing = false

    init { syncCookies() }

    fun syncCookies() {
        if (syncing || _cookiesReady.value) return
        syncing = true
        _syncFailed.value = false
        viewModelScope.launch {
            try {
                loginHelper.syncAuthCookies()
                _cookiesReady.value = true
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                _syncFailed.value = true
            } finally {
                syncing = false
            }
        }
    }
}
