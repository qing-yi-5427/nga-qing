package com.qingyi5427.ngaqing.ui.compose

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.local.RequestPreferences
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import android.util.Log
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NewTopicViewModel @Inject constructor(
    private val repo: NgaRepository,
    prefs: UserPreferences,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    val fid: String = savedStateHandle["fid"] ?: ""
    val stid: String? = savedStateHandle["stid"]
    val boardName: String = savedStateHandle["name"] ?: "版块"
    private val draftKey = "new:$fid:${stid.orEmpty()}"
    val ngaDomain: StateFlow<String> = prefs.ngaDomain.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        NgaDomains.DEFAULT_HOST
    )

    private val _draft = MutableStateFlow<DraftEntity?>(null)
    val draft: StateFlow<DraftEntity?> = _draft.asStateFlow()
    private val _draftLoaded = MutableStateFlow(false)
    val draftLoaded: StateFlow<Boolean> = _draftLoaded.asStateFlow()
    private val _draftFeedback = MutableStateFlow(DraftFeedback.Idle)
    internal val draftFeedback = _draftFeedback.asStateFlow()
    private val _publishing = MutableStateFlow(false)
    val publishing: StateFlow<Boolean> = _publishing.asStateFlow()
    private val _result = MutableStateFlow<String?>(null)
    val result: StateFlow<String?> = _result.asStateFlow()
    private val _publishSucceeded = MutableStateFlow(false)
    val publishSucceeded: StateFlow<Boolean> = _publishSucceeded.asStateFlow()
    private var session: RequestPreferences? = null
    private var loadJob: Job? = null
    private var draftVersion = 0L

    init {
        loadDraft()
    }

    fun loadDraft() {
        if (_draftLoaded.value || loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _draftFeedback.value = DraftFeedback.Loading
            try {
                val owner = repo.captureSession()
                session = owner
                DraftWrites.await(DraftWrites.Destination(repo, owner.uid, draftKey))
                _draft.value = repo.draft(draftKey, owner)
                _draftFeedback.value = if (_draft.value == null) DraftFeedback.Idle else DraftFeedback.Restored
                _draftLoaded.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NgaDraft", "主题草稿读取失败", e)
                _draftFeedback.value = DraftFeedback.RestoreFailed
            }
        }
    }

    fun saveDraft(subject: String, content: String, immediate: Boolean = false) {
        if (_publishSucceeded.value || !_draftLoaded.value) return
        val owner = session ?: return
        val current = _draft.value
        if (subject == current?.subject.orEmpty() && content == current?.content.orEmpty() &&
            _draftFeedback.value != DraftFeedback.SaveFailed &&
            !(immediate && _draftFeedback.value == DraftFeedback.Saving)) return
        val item = DraftEntity(
            key = draftKey,
            kind = "new",
            fid = fid,
            stid = stid.orEmpty(),
            subject = subject,
            content = content
        )
        _draft.value = item.takeUnless { subject.isBlank() && content.isBlank() }
        _draftFeedback.value = DraftFeedback.Saving
        val version = ++draftVersion
        DraftWrites.enqueue(DraftWrites.Destination(repo, owner.uid, draftKey), immediate) {
            try {
                if (subject.isBlank() && content.isBlank()) repo.deleteDraft(draftKey, owner)
                else repo.saveDraft(item, owner)
                withContext(Dispatchers.Main.immediate) {
                    if (version == draftVersion) {
                        _draftFeedback.value = if (_draft.value == null) DraftFeedback.Idle else DraftFeedback.Saved
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NgaDraft", "主题草稿保存失败", e)
                withContext(Dispatchers.Main.immediate) {
                    if (version == draftVersion) _draftFeedback.value = DraftFeedback.SaveFailed
                }
            }
        }
    }

    fun flushDraft() {
        if (_draftFeedback.value == DraftFeedback.Saving || _draftFeedback.value == DraftFeedback.SaveFailed) {
            val latest = _draft.value
            saveDraft(latest?.subject.orEmpty(), latest?.content.orEmpty(), immediate = true)
        }
    }

    fun publish(subject: String, content: String) {
        if (!_draftLoaded.value || _publishing.value || _publishSucceeded.value ||
            subject.isBlank() || content.isBlank()) return
        _publishing.value = true
        _result.value = null
        _publishSucceeded.value = false
        viewModelScope.launch {
            val owner = session
            if (owner == null || !repo.isSessionCurrent(owner)) {
                _publishing.value = false
                _result.value = "账号已切换，请重新打开编辑器后再发布"
                return@launch
            }
            val response = repo.publish(
                action = "new",
                fid = fid,
                stid = stid,
                subject = subject.trim(),
                content = content.trim(),
                session = owner
            )
            response.onSuccess {
                draftVersion++
                DraftWrites.enqueue(DraftWrites.Destination(repo, owner.uid, draftKey), immediate = true) {
                    try {
                        repo.deleteDraft(draftKey, owner)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("NgaDraft", "主题发布后清理草稿失败", e)
                    }
                }
                _draft.value = null
                _publishSucceeded.value = true
                _result.value = it
            }.onFailure {
                if (it is CancellationException) throw it
                _result.value = it.message ?: "发布失败"
            }
            _publishing.value = false
        }
    }

    fun consumeResult() { _result.value = null }
}
