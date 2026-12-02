package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpsAuthInterceptor(
    private val tokenProvider: () -> String?,
    private val deviceIdProvider: () -> String
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (!original.url.isHttps) {
            throw IOException("Blocked non-HTTPS request. Only HTTPS endpoints are allowed.")
        }
        val token = tokenProvider()?.trim().orEmpty()
        if (token.isEmpty()) {
            throw IOException("Device API token is missing. Configure token in Settings.")
        }
        val request = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .header("X-Device-Id", deviceIdProvider().trim())
            .header("Accept", "application/json")
            .header("User-Agent", "DotSmsGateway-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return chain.proceed(request)
    }
}

class BackendClientFactory(
    private val tokenProvider: () -> String?,
    private val deviceIdProvider: () -> String
) {
    private val moshi: Moshi = Moshi.Builder().build()

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedService: DotPhpApiService? = null

    fun createService(baseUrl: String): Result<DotPhpApiService> {
        val normalized = normalizeAndValidateHttpsUrl(baseUrl)
            ?: return Result.failure(IllegalArgumentException("Invalid HTTPS URL"))

        val existing = cachedService
        if (existing != null && cachedBaseUrl == normalized) {
            return Result.success(existing)
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .addInterceptor(HttpsAuthInterceptor(tokenProvider, deviceIdProvider))
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        val service = retrofit.create(DotPhpApiService::class.java)
        cachedBaseUrl = normalized
        cachedService = service
        return Result.success(service)
    }

    companion object {
        fun normalizeAndValidateHttpsUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return null
            val withTrailingSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            val parsed = withTrailingSlash.toHttpUrlOrNull() ?: return null
            if (!parsed.isHttps) return null
            if (parsed.host.isBlank()) return null
            return parsed.toString()
        }
    }
}
