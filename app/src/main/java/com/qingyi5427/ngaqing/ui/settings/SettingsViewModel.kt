package com.qingyi5427.ngaqing.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.local.NgaDomains
import com.qingyi5427.ngaqing.data.local.ReadingDockMode
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: UserPreferences,
    private val loginHelper: LoginHelper,
    private val repo: NgaRepository
) : ViewModel() {

    val themeMode: StateFlow<String> =
        prefs.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, "system")
    val ngaDomain: StateFlow<String> =
        prefs.ngaDomain.stateIn(viewModelScope, SharingStarted.Eagerly, NgaDomains.DEFAULT_HOST)
    val blacklistUsers: StateFlow<Set<String>> =
        prefs.blacklistUsers.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val blacklistKeywords: StateFlow<Set<String>> =
        prefs.blacklistKeywords.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val readingTextScale: StateFlow<Float> =
        prefs.readingTextScale.stateIn(viewModelScope, SharingStarted.Eagerly, 1f)
    val readingLineSpacing: StateFlow<Float> =
        prefs.readingLineSpacing.stateIn(viewModelScope, SharingStarted.Eagerly, 1f)
    val showSignatures: StateFlow<Boolean> =
        prefs.showSignatures.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val readingDockMode: StateFlow<ReadingDockMode> =
        prefs.readingDockMode.stateIn(viewModelScope, SharingStarted.Eagerly, ReadingDockMode.AUTO)
    val accounts = prefs.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val activeUid = prefs.uid.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    fun setTheme(mode: String) {
        viewModelScope.launch { prefs.setTheme(mode) }
    }

    fun setReadingTextScale(value: Float) {
        viewModelScope.launch { prefs.setReadingTextScale(value) }
    }

    fun setReadingLineSpacing(value: Float) {
        viewModelScope.launch { prefs.setReadingLineSpacing(value) }
    }

    fun setShowSignatures(value: Boolean) {
        viewModelScope.launch { prefs.setShowSignatures(value) }
    }

    fun setReadingDockMode(mode: ReadingDockMode) {
        viewModelScope.launch { prefs.setReadingDockMode(mode) }
    }

    suspend fun cacheUsage(uid: String) = repo.cacheUsage(uid)

    suspend fun clearGroup(uid: String, kind: String) = repo.clearGroup(uid, kind)

    private val _accountBusy = MutableStateFlow(false)
    val accountBusy = _accountBusy.asStateFlow()
    private val _accountIssue = MutableStateFlow<String?>(null)
    val accountIssue = _accountIssue.asStateFlow()

    fun dismissAccountIssue() { _accountIssue.value = null }

    // DataStore can already have committed when the system WebView fails.
    // Never replay a removal or expose exception text containing account details.
    private fun accountAction(action: suspend () -> Unit) {
        if (_accountBusy.value) return
        _accountBusy.value = true
        _accountIssue.value = null
        viewModelScope.launch {
            try {
                action()
            } catch (_: TimeoutCancellationException) {
                _accountIssue.value = "等待网页登录状态同步超时，请先核对当前账号和访问域名。"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _accountIssue.value = "无法确认操作结果，请先核对当前账号和访问域名。"
            } finally {
                _accountBusy.value = false
            }
        }
    }

    fun switchAccount(uid: String) = accountAction {
        check(loginHelper.switchAccount(uid))
    }

    fun removeAccount(uid: String) = accountAction {
        loginHelper.removeAccount(uid)
    }

    fun setNgaDomain(host: String) = accountAction {
        prefs.setNgaDomain(host)
        loginHelper.syncAuthCookies()
    }

    fun setBlacklistUsers(set: Set<String>) {
        viewModelScope.launch { prefs.setBlacklistUsers(set) }
    }

    fun setBlacklistKeywords(set: Set<String>) {
        viewModelScope.launch { prefs.setBlacklistKeywords(set) }
    }

    fun addBlacklistUser(name: String) {
        viewModelScope.launch {
            val cur = prefs.blacklistUsers.first()
            prefs.setBlacklistUsers(cur + name)
        }
    }

    fun removeBlacklistUser(name: String) {
        viewModelScope.launch {
            prefs.setBlacklistUsers(prefs.blacklistUsers.first() - name)
        }
    }

    fun addBlacklistKeyword(kw: String) {
        viewModelScope.launch {
            prefs.setBlacklistKeywords(prefs.blacklistKeywords.first() + kw)
        }
    }

    fun removeBlacklistKeyword(kw: String) {
        viewModelScope.launch {
            prefs.setBlacklistKeywords(prefs.blacklistKeywords.first() - kw)
        }
    }

    fun logout() = accountAction {
        loginHelper.clearAuth()
    }
}
