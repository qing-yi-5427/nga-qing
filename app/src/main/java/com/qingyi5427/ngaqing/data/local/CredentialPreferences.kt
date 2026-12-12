package com.qingyi5427.ngaqing.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountCipher internal constructor(private val secret: () -> SecretKey) {
    @Inject constructor() : this({
        val alias = "nga-qing-accounts-v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    })

    private val key by lazy(secret)
    fun encrypt(name: String, text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(name.toByteArray())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(name: String, value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }
}

/** Keep legacy preference names in memory. Only sealed values reach the underlying store. */
internal class CredentialPreferences(
    private val store: DataStore<Preferences>,
    private val cipher: AccountCipher
) : DataStore<Preferences> {
    private val keys = listOf("cid", "accounts").associate {
        stringPreferencesKey(it) to stringPreferencesKey("sealed_$it")
    }

    // All readers still observe the backing store, including changes to the same UID.
    // Only reuse a decoded immutable snapshot when the complete stored value matches.
    private var lastOpened: Pair<Preferences, Preferences>? = null

    override val data = store.data.map { stored ->
        if (keys.keys.any(stored::contains)) updateData { it } else open(stored)
    }.flowOn(Dispatchers.IO)

    @Synchronized
    private fun open(stored: Preferences): Preferences {
        lastOpened?.let { (previous, decoded) -> if (previous == stored) return decoded }
        val decoded = stored.toMutablePreferences().apply {
            for ((plain, sealed) in keys) {
                remove(sealed)?.let { this[plain] = cipher.decrypt(plain.name, it) }
            }
        }.toPreferences()
        lastOpened = stored to decoded
        return decoded
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = withContext(Dispatchers.IO) {
        val result = store.updateData { stored ->
            val before = open(stored)
            val after = transform(before)
            after.toMutablePreferences().apply {
                for ((plain, sealed) in keys) {
                    val value = remove(plain) ?: continue
                    this[sealed] = stored[sealed]?.takeIf { value == before[plain] }
                        ?: cipher.encrypt(plain.name, value)
                }
            }.toPreferences()
        }
        open(result)
    }
}
