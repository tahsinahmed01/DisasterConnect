package com.disasterconnect.data.remote

import com.disasterconnect.data.security.TokenStore
import javax.inject.Inject
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        if (path.startsWith("/auth/")) {
            return chain.proceed(original)
        }

        val token = tokenStore.getAccessTokenBlocking()
        if (token.isNullOrBlank()) {
            return chain.proceed(original)
        }

        val authorized = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
        return chain.proceed(authorized)
    }
}
