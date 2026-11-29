package com.qingyi5427.ngaqing.data.remote

import okhttp3.ResponseBody
import okio.ByteString.Companion.decodeHex
import retrofit2.Converter
import retrofit2.Retrofit
import java.lang.reflect.Type
import java.nio.charset.Charset

/**
 * Older NGA responses have no charset header and use the GBK/GB18030 family.
 * A BOM or declared charset takes precedence when the endpoint provides one.
 */
class GbkConverterFactory : Converter.Factory() {
    override fun responseBodyConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<ResponseBody, *>? {
        if (type == String::class.java) {
            return Converter<ResponseBody, String> { body ->
                body.use {
                    val source = it.source()
                    val charset = if (source.rangeEquals(0, UTF8_BOM)) {
                        source.skip(UTF8_BOM.size.toLong())
                        Charsets.UTF_8
                    } else it.contentType()?.charset() ?: NGA_CHARSET
                    source.readString(charset)
                }
            }
        }
        return null
    }

    private companion object {
        val UTF8_BOM = "efbbbf".decodeHex()
        val NGA_CHARSET: Charset = Charset.forName("GB18030")
    }
}
