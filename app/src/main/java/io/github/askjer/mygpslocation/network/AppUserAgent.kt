package io.github.askjer.mygpslocation.network

import io.github.askjer.mygpslocation.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.util.concurrent.TimeUnit

object AppUserAgent {
    const val REPOSITORY_URL = "https://github.com/AskJer/My-GPS-Location"

    val headerValue: String
        get() = "My-GPS-Location/${BuildConfig.VERSION_NAME} (+$REPOSITORY_URL)"

    fun createOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(UserAgentInterceptor(headerValue))
            .build()
    }
}

private class UserAgentInterceptor(
    private val userAgent: String
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val updated = chain.request()
            .newBuilder()
            .header("User-Agent", userAgent)
            .build()
        return chain.proceed(updated)
    }
}
