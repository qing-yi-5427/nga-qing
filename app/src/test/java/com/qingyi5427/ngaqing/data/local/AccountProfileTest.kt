package com.qingyi5427.ngaqing.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class AccountProfileTest {
    private val prefs = testUserPreferences(ApplicationProvider.getApplicationContext<Context>())

    @Test fun concurrentReadersReuseOnlyTheUnchangedEncryptedSnapshot() = runBlocking {
        val cid = stringPreferencesKey("cid")
        val sealed = stringPreferencesKey("sealed_cid")
        val accounts = stringPreferencesKey("sealed_accounts")
        val raw = MutableStateFlow(preferencesOf(sealed to "first", accounts to "list"))
        val store = mockk<DataStore<Preferences>>()
        every { store.data } returns raw
        val cipher = mockk<AccountCipher>()
        every { cipher.decrypt(any(), any()) } answers { "opened-${secondArg<String>()}" }
        val secured = CredentialPreferences(store, cipher)
        val values = List(16) { async { secured.data.first()[cid] } }.awaitAll()
        assertTrue(values.all { it == "opened-first" })
        verify(exactly = 2) { cipher.decrypt(any(), any()) }
        raw.value = preferencesOf(sealed to "second", accounts to "list")
        assertEquals("opened-second", secured.data.first()[cid])
        raw.value = preferencesOf()
        assertFalse(secured.data.first().contains(cid))
    }

    @Test fun legacySecretsMigrateTogetherAndCanReopen() = kotlinx.coroutines.runBlocking {
        val cid = androidx.datastore.preferences.core.stringPreferencesKey("cid")
        val accounts = androidx.datastore.preferences.core.stringPreferencesKey("accounts")
        val state = kotlinx.coroutines.flow.MutableStateFlow(
            androidx.datastore.preferences.core.preferencesOf(cid to "legacy-token", accounts to "legacy-accounts"))
        val store = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = state
            override suspend fun updateData(transform: suspend (androidx.datastore.preferences.core.Preferences) ->
                androidx.datastore.preferences.core.Preferences) = transform(state.value).also { state.value = it }
        }
        val secured = CredentialPreferences(store, testAccountCipher)
        assertEquals("legacy-token", secured.data.first()[cid])
        check(state.value[cid] == null && state.value[accounts] == null)
        check(state.value.asMap().values.none { it.toString().contains("legacy") })
        assertEquals("legacy-accounts", CredentialPreferences(store, testAccountCipher).data.first()[accounts])
    }

    @Test fun oldLoginCanGainProfileWithoutChangingSessionRevision() = runBlocking {
        prefs.saveAuth("profile-old-101", "fixture-cid-101", "")
        val session = prefs.requestPreferences()
        assertEquals("", prefs.accountDisplay.first().username)

        assertTrue(prefs.saveProfileIfCurrent(session, session.uid,
            "示例用户", "https://img.nga.cn/example-avatar.png"))
        assertEquals(session.revision, prefs.requestPreferences().revision)
        assertEquals(AccountDisplay(session.uid, "示例用户",
            "https://img.nga.cn/example-avatar.png", session.revision),
            prefs.accountDisplay.first())

        // The WebView login cookie does not contain a name. Re-authentication must not erase it.
        prefs.saveAuth(session.uid, "fixture-new-cid-101", "")
        assertEquals("示例用户", prefs.accountDisplay.first().username)
        assertEquals("https://img.nga.cn/example-avatar.png", prefs.accountDisplay.first().avatar)
    }

    @Test fun accountSwitchAndStaleRoundTripCannotMixProfileMetadata() = runBlocking {
        prefs.saveAuth("profile-a-102", "fixture-cid-a", "")
        val oldA = prefs.requestPreferences()
        assertTrue(prefs.saveProfileIfCurrent(oldA, oldA.uid, "甲用户", "https://img.nga.cn/a.png"))

        prefs.saveAuth("profile-b-102", "fixture-cid-b", "")
        val b = prefs.requestPreferences()
        assertFalse(prefs.saveProfileIfCurrent(oldA, oldA.uid, "过期甲用户", "https://img.nga.cn/stale.png"))
        assertTrue(prefs.saveProfileIfCurrent(b, b.uid, "乙用户", "https://img.nga.cn/b.png"))
        assertEquals("乙用户", prefs.accountDisplay.first().username)

        assertTrue(prefs.switchAccount(oldA.uid))
        val newA = prefs.requestPreferences()
        assertFalse(prefs.saveProfileIfCurrent(oldA, oldA.uid, "过期甲用户", "https://img.nga.cn/stale.png"))
        assertFalse(prefs.saveProfileIfCurrent(newA, b.uid, "乙用户", "https://img.nga.cn/b.png"))
        assertEquals("甲用户", prefs.accountDisplay.first().username)
        assertEquals("https://img.nga.cn/a.png", prefs.accountDisplay.first().avatar)
        assertTrue(prefs.switchAccount(b.uid))
        assertEquals("乙用户", prefs.accountDisplay.first().username)
        assertEquals("https://img.nga.cn/b.png", prefs.accountDisplay.first().avatar)
    }

    @Test fun missingOrNumericNameAndEmptyAvatarDoNotEraseKnownProfile() = runBlocking {
        prefs.saveAuth("profile-known-103", "fixture-cid-103", "保留昵称")
        val session = prefs.requestPreferences()
        assertTrue(prefs.saveProfileIfCurrent(session, session.uid,
            "保留昵称", "https://img.nga.cn/known.png"))
        assertTrue(prefs.saveProfileIfCurrent(session, session.uid, session.uid, ""))
        assertEquals("保留昵称", prefs.accountDisplay.first().username)
        assertEquals("https://img.nga.cn/known.png", prefs.accountDisplay.first().avatar)
        assertEquals(session.revision, prefs.requestPreferences().revision)
    }
}
