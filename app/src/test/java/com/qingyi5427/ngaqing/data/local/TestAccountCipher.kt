package com.qingyi5427.ngaqing.data.local

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import javax.crypto.KeyGenerator

internal val testAccountCipher = AccountCipher { KeyGenerator.getInstance("AES").generateKey() }

private val Context.testPreferencesStore by preferencesDataStore("test_user_prefs")

internal fun testUserPreferences(context: Context) =
    UserPreferences(CredentialPreferences(context.testPreferencesStore, testAccountCipher))
