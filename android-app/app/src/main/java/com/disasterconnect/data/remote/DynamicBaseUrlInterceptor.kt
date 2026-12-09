package com.disasterconnect.data.remote

import com.disasterconnect.core.network.ServerConfig
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

@Singleton
class DynamicBaseUrlInterceptor @Inject constructor(
    private val serverConfig: ServerConfig
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val targetBase = serverConfig.getBaseUrl().toHttpUrlOrNull()
            ?: return chain.proceed(original)

        val rewrittenUrl = rewriteUrl(original.url, targetBase)
        val updatedRequest = original.newBuilder()
            .url(rewrittenUrl)
            .build()
        return chain.proceed(updatedRequest)
    }

    companion object {
        fun rewriteUrl(original: HttpUrl, targetBase: HttpUrl): HttpUrl {
            val builder = original.newBuilder()
                .scheme(targetBase.scheme)
                .host(targetBase.host)
                .port(targetBase.port)

            val baseSegments = targetBase.encodedPathSegments.filter { it.isNotEmpty() }
            if (baseSegments.isNotEmpty()) {
                val originalSegments = original.encodedPathSegments.filter { it.isNotEmpty() }
                builder.encodedPath("/")
                baseSegments.forEach { builder.addEncodedPathSegment(it) }
                originalSegments.forEach { builder.addEncodedPathSegment(it) }
                if (original.encodedPath.endsWith("/") && originalSegments.isNotEmpty()) {
                    builder.addEncodedPathSegment("")
                }
            }
            return builder.build()
        }
    }
}
