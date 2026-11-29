package com.qingyi5427.ngaqing.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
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

    override val data = flow {
        val snapshot = store.data.first()
        if (keys.keys.any(snapshot::contains)) {
            updateData { it }
        }
        emitAll(store.data.map(::open))
    }

    private fun open(stored: Preferences): Preferences = stored.toMutablePreferences().apply {
        for ((plain, sealed) in keys) {
            remove(sealed)?.let { this[plain] = cipher.decrypt(plain.name, it) }
        }
    }.toPreferences()

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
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
        return open(result)
    }
}
