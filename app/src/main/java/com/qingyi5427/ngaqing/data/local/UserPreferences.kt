package com.qingyi5427.ngaqing.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.qingyi5427.ngaqing.data.model.ThreadItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

data class SavedAccount(val uid: String, val cid: String, val username: String, val avatar: String = "")
data class RequestPreferences(val uid: String, val cid: String, val ngaDomain: String, val revision: Long = 0L)
data class AccountDisplay(val uid: String = "", val username: String = "", val avatar: String = "", val revision: Long = 0L)

internal data class HomePreferences(
    val session: RequestPreferences,
    val theme: String,
    val textScale: Float,
    val lineSpacing: Float,
    val showSignatures: Boolean
)

enum class ReadingDockMode { AUTO, BOOKS }

private val Context.dataStore by preferencesDataStore("user_prefs")

@Singleton
class UserPreferences internal constructor(private val ds: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) {
    @Inject constructor(@ApplicationContext context: Context, cipher: AccountCipher) :
        this(CredentialPreferences(context.dataStore, cipher))
    private val preferenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cachedRequestPreferences: RequestPreferences? = null

    init {
        preferenceScope.launch {
            ds.data.collect { values ->
                updateCachedRequestPreferences(values.toRequestPreferences())
            }
        }
    }

    // One UI subscription owned by the activity, independent of the process-wide
    // credential observer. Never combine appearance and session from different reads.
    internal val home: Flow<HomePreferences> = ds.data.map { values ->
        HomePreferences(
            values.toRequestPreferences(), values[KEY_THEME] ?: "system",
            values.textScale(), values.lineSpacing(), values[KEY_SHOW_SIGNATURES] ?: true
        )
    }.distinctUntilChanged()

    val uid: Flow<String> = ds.data.map { it[KEY_UID].orEmpty() }.distinctUntilChanged()
    val cid: Flow<String> = ds.data.map { it[KEY_CID].orEmpty() }
    val uname: Flow<String> = ds.data.map { it[KEY_UNAME].orEmpty() }
    val accountDisplay: Flow<AccountDisplay> = ds.data.map {
        AccountDisplay(it[KEY_UID].orEmpty(), it[KEY_UNAME].orEmpty(), it[KEY_AVATAR].orEmpty(),
            it[KEY_SESSION_REVISION] ?: 0L)
    }
    val isLoggedIn: Flow<Boolean> = ds.data.map { !it[KEY_UID].isNullOrBlank() && !it[KEY_CID].isNullOrBlank() }

    val themeMode: Flow<String> = ds.data.map { it[KEY_THEME] ?: "system" }
    val ngaDomain: Flow<String> = ds.data.map { NgaDomains.normalizeHost(it[KEY_NGA_DOMAIN]) }
    private fun androidx.datastore.preferences.core.Preferences.textScale() =
        (this[KEY_READING_TEXT_SCALE] ?: 1f).coerceIn(0.9f, 1.35f)
    private fun androidx.datastore.preferences.core.Preferences.lineSpacing() =
        (this[KEY_READING_LINE_SPACING] ?: 1f).coerceIn(0.9f, 1.25f)
    val readingTextScale: Flow<Float> = ds.data.map { it.textScale() }
    val readingLineSpacing: Flow<Float> = ds.data.map { it.lineSpacing() }
    val showSignatures: Flow<Boolean> = ds.data.map { it[KEY_SHOW_SIGNATURES] ?: true }
    val readingDockMode: Flow<ReadingDockMode> = ds.data.map { values ->
        runCatching { ReadingDockMode.valueOf(values[KEY_READING_DOCK_MODE] ?: ReadingDockMode.AUTO.name) }
            .getOrDefault(ReadingDockMode.AUTO)
    }
    val accounts: Flow<List<SavedAccount>> = ds.data.map { parseAccounts(it[KEY_ACCOUNTS]) }
    val session: Flow<RequestPreferences> = ds.data.map { it.toRequestPreferences() }

    /** OkHttp 每个请求只读取一次 DataStore 快照，避免分别启动三个 Flow collector。 */
    fun requestPreferencesOrNull(): RequestPreferences? = cachedRequestPreferences

    suspend fun requestPreferences(): RequestPreferences =
        ds.data.first().toRequestPreferences().also(::updateCachedRequestPreferences)

    private fun updateCachedRequestPreferences(value: RequestPreferences) {
        synchronized(this) {
            if (value.revision >= (cachedRequestPreferences?.revision ?: -1L)) {
                cachedRequestPreferences = value
            }
        }
    }

    val blacklistUsers: Flow<Set<String>> = ds.data.map { csv(it[KEY_BL_USERS]) }
    val blacklistKeywords: Flow<Set<String>> = ds.data.map { csv(it[KEY_BL_KEYWORDS]) }

    suspend fun saveAuth(uid: String, cid: String, uname: String) {
        val updated = ds.edit {
            val previous = parseAccounts(it[KEY_ACCOUNTS]).firstOrNull { account -> account.uid == uid }
            val username = uname.takeIf { value -> value.isNotBlank() && value != uid }
                ?: previous?.username?.takeIf(String::isNotBlank)
                ?: if (it[KEY_UID] == uid) it[KEY_UNAME].orEmpty() else ""
            val avatar = previous?.avatar?.takeIf(String::isNotBlank)
                ?: if (it[KEY_UID] == uid) it[KEY_AVATAR].orEmpty() else ""
            it[KEY_UID] = uid
            it[KEY_CID] = cid
            it[KEY_UNAME] = username
            it[KEY_AVATAR] = avatar
            val accounts = parseAccounts(it[KEY_ACCOUNTS]).filterNot { account -> account.uid == uid } +
                SavedAccount(uid, cid, username, avatar)
            it[KEY_ACCOUNTS] = encodeAccounts(accounts)
            it[KEY_SESSION_REVISION] = (it[KEY_SESSION_REVISION] ?: 0L) + 1L
        }
        updateCachedRequestPreferences(updated.toRequestPreferences())
    }

    /** Profile responses belong to the request's original session, including its revision. */
    suspend fun saveProfileIfCurrent(
        session: RequestPreferences,
        profileUid: String,
        username: String,
        avatar: String
    ): Boolean {
        var saved = false
        ds.edit {
            if (session.uid.isBlank() || profileUid != session.uid ||
                it[KEY_UID] != session.uid || it[KEY_CID] != session.cid ||
                (it[KEY_SESSION_REVISION] ?: 0L) != session.revision) return@edit
            val existing = parseAccounts(it[KEY_ACCOUNTS])
            val account = existing.firstOrNull { entry -> entry.uid == session.uid }
                ?: SavedAccount(session.uid, session.cid, it[KEY_UNAME].orEmpty(), it[KEY_AVATAR].orEmpty())
            val safeName = username.trim().takeIf { value -> value.isNotBlank() && value != session.uid }
                ?: account.username.ifBlank { it[KEY_UNAME].orEmpty() }
            val safeAvatar = avatar.trim().ifBlank { account.avatar.ifBlank { it[KEY_AVATAR].orEmpty() } }
            it[KEY_UNAME] = safeName
            it[KEY_AVATAR] = safeAvatar
            it[KEY_ACCOUNTS] = encodeAccounts(existing.filterNot { entry -> entry.uid == session.uid } +
                account.copy(username = safeName, avatar = safeAvatar))
            saved = true
        }
        return saved
    }

    suspend fun clearAuth() {
        val updated = ds.edit {
            val activeUid = it[KEY_UID]
            if (!activeUid.isNullOrBlank()) {
                it[KEY_ACCOUNTS] = encodeAccounts(
                    parseAccounts(it[KEY_ACCOUNTS]).filterNot { account -> account.uid == activeUid }
                )
            }
            it.remove(KEY_UID)
            it.remove(KEY_CID)
            it.remove(KEY_UNAME)
            it.remove(KEY_AVATAR)
            it[KEY_SESSION_REVISION] = (it[KEY_SESSION_REVISION] ?: 0L) + 1L
        }
        updateCachedRequestPreferences(updated.toRequestPreferences())
    }

    suspend fun switchAccount(uid: String): Boolean {
        var switched = false
        val updated = ds.edit {
            val account = parseAccounts(it[KEY_ACCOUNTS]).firstOrNull { account -> account.uid == uid }
            if (account != null) {
                it[KEY_UID] = account.uid
                it[KEY_CID] = account.cid
                it[KEY_UNAME] = account.username
                it[KEY_AVATAR] = account.avatar
                switched = true
                it[KEY_SESSION_REVISION] = (it[KEY_SESSION_REVISION] ?: 0L) + 1L
            }
        }
        updateCachedRequestPreferences(updated.toRequestPreferences())
        return switched
    }

    suspend fun removeAccount(uid: String) {
        val updated = ds.edit {
            it[KEY_ACCOUNTS] = encodeAccounts(
                parseAccounts(it[KEY_ACCOUNTS]).filterNot { account -> account.uid == uid }
            )
            if (it[KEY_UID] == uid) {
                it.remove(KEY_UID)
                it.remove(KEY_CID)
                it.remove(KEY_UNAME)
                it.remove(KEY_AVATAR)
                it[KEY_SESSION_REVISION] = (it[KEY_SESSION_REVISION] ?: 0L) + 1L
            }
        }
        updateCachedRequestPreferences(updated.toRequestPreferences())
    }

    suspend fun setTheme(mode: String) {
        ds.edit { it[KEY_THEME] = mode }
    }

    suspend fun setNgaDomain(host: String) {
        ds.edit { it[KEY_NGA_DOMAIN] = NgaDomains.normalizeHost(host) }
    }

    suspend fun setReadingTextScale(value: Float) {
        ds.edit { it[KEY_READING_TEXT_SCALE] = value.coerceIn(0.9f, 1.35f) }
    }

    suspend fun setReadingLineSpacing(value: Float) {
        ds.edit { it[KEY_READING_LINE_SPACING] = value.coerceIn(0.9f, 1.25f) }
    }

    suspend fun setShowSignatures(value: Boolean) {
        ds.edit { it[KEY_SHOW_SIGNATURES] = value }
    }

    suspend fun setReadingDockMode(mode: ReadingDockMode) {
        ds.edit { it[KEY_READING_DOCK_MODE] = mode.name }
    }

    suspend fun setBlacklistUsers(set: Set<String>) {
        ds.edit { it[KEY_BL_USERS] = set.joinToString(",") }
    }

    suspend fun setBlacklistKeywords(set: Set<String>) {
        ds.edit { it[KEY_BL_KEYWORDS] = set.joinToString(",") }
    }

    fun toThread(item: ThreadItem) = item

    private fun csv(s: String?): Set<String> =
        s?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    private fun parseAccounts(raw: String?): List<SavedAccount> = runCatching {
        val array = JSONArray(raw ?: "[]")
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uid = item.optString("uid")
                val cid = item.optString("cid")
                if (uid.isNotBlank() && cid.isNotBlank()) {
                    add(SavedAccount(uid, cid, item.optString("username"), item.optString("avatar")))
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeAccounts(accounts: List<SavedAccount>): String = JSONArray().apply {
        accounts.forEach { account ->
            put(JSONObject().apply {
                put("uid", account.uid)
                put("cid", account.cid)
                put("username", account.username)
                put("avatar", account.avatar)
            })
        }
    }.toString()

    private fun androidx.datastore.preferences.core.Preferences.toRequestPreferences() =
        RequestPreferences(
            uid = this[KEY_UID].orEmpty(),
            cid = this[KEY_CID].orEmpty(),
            ngaDomain = NgaDomains.normalizeHost(this[KEY_NGA_DOMAIN]),
            revision = this[KEY_SESSION_REVISION] ?: 0L
        )

    companion object {
        val KEY_UID = stringPreferencesKey("uid")
        val KEY_CID = stringPreferencesKey("cid")
        val KEY_UNAME = stringPreferencesKey("uname")
        val KEY_AVATAR = stringPreferencesKey("avatar")
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_NGA_DOMAIN = stringPreferencesKey("nga_domain")
        val KEY_READING_TEXT_SCALE = floatPreferencesKey("reading_text_scale")
        val KEY_READING_LINE_SPACING = floatPreferencesKey("reading_line_spacing")
        val KEY_SHOW_SIGNATURES = booleanPreferencesKey("show_signatures")
        val KEY_READING_DOCK_MODE = stringPreferencesKey("reading_dock_mode")
        val KEY_ACCOUNTS = stringPreferencesKey("accounts")
        val KEY_SESSION_REVISION = longPreferencesKey("session_revision")
        val KEY_BL_USERS = stringPreferencesKey("bl_users")
        val KEY_BL_KEYWORDS = stringPreferencesKey("bl_keywords")
    }
}
