package com.qingyi5427.ngaqing

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.remote.NgaImageInterceptor
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class NgaApplication : Application(), ImageLoaderFactory {
    @Inject lateinit var okHttpClient: dagger.Lazy<OkHttpClient>
    @Inject lateinit var prefs: UserPreferences

    /** Coil 与 Retrofit 共用请求头和 cookie 策略，受限附件不再走匿名图片请求。 */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .callFactory { okHttpClient.get() }
        .components {
            add(NgaImageInterceptor(prefs))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .build()
}
