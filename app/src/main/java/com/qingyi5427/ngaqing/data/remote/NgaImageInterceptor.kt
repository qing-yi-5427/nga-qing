package com.qingyi5427.ngaqing.data.remote

import android.net.Uri
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageResult
import com.qingyi5427.ngaqing.data.local.UserPreferences
import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Applied before Coil consults either cache, including original-image and inline requests. */
internal class NgaImageInterceptor(private val prefs: UserPreferences) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = when (val data = request.data) {
            is String -> data.toHttpUrlOrNull()
            is Uri -> data.toString().toHttpUrlOrNull()
            is HttpUrl -> data
            else -> null
        } ?: return chain.proceed(request)
        if (!NgaAuthPolicy.isTrusted(url)) return chain.proceed(request)

        val publicIcon = NgaResourceUrls.isPublicIcon(url)
        val snapshot = if (publicIcon) null else prefs.requestPreferencesOrNull() ?: prefs.requestPreferences()
        val access = if (snapshot == null) NgaImageAccess.Public
            else NgaImageAccess.Account(snapshot.uid, snapshot.revision)
        val owner = snapshot?.uid
        val prefix = when {
            publicIcon -> "nga-image:v1:public:"
            owner.isNullOrEmpty() -> "nga-image:v1:guest:"
            else -> "nga-image:v1:account:${owner.length}:$owner:"
        }
        val scoped = request.newBuilder()
            .diskCacheKey(prefix + (request.diskCacheKey ?: url.toString()))
            .tag(NgaImageAccess::class.java, access)
            .apply {
                val custom = request.memoryCacheKey
                if (custom == null) setParameter("nga-image-cache-scope", prefix, prefix)
                else memoryCacheKey(MemoryCache.Key(prefix + custom.key, custom.extras))
            }
            .build()

        val result = chain.proceed(scoped)
        // An A request may finish while B is active, but never return its image to that session.
        if (access is NgaImageAccess.Account && prefs.requestPreferencesOrNull()?.let(access::matches) != true) {
            return ErrorResult(null, scoped, IOException("NGA image account changed"))
        }
        return result
    }
}
