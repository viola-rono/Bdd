package com.telefam.company.app.data.remote

import com.squareup.moshi.Moshi
import com.telefam.company.app.BuildConfig
import okhttp3.Authenticator
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object TelefamNetworkClient {

    fun sanitizedBaseUrl(): String {
        val raw = BuildConfig.TELEFAM_API_BASE_URL.trim()
        val withHttps = when {
            raw.startsWith("https://", ignoreCase = true) -> raw
            raw.isEmpty() -> "https://api.telefam.company/"
            else -> "https://${raw.removePrefix("http://")}"
        }
        return if (withHttps.endsWith("/")) withHttps else "$withHttps/"
    }

    fun webSocketUrl(): String {
        val base = sanitizedBaseUrl().removeSuffix("/")
        val wss = base.replaceFirst("https://", "wss://", ignoreCase = true)
        return "$wss/v1/chats/ws"
    }

    fun createOkHttpClient(
        deviceFingerprintProvider: () -> String,
        authenticator: Authenticator? = null
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.RESTRICTED_TLS))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .header("X-Telefam-Device-FP", deviceFingerprintProvider())
                    .build()
                chain.proceed(req)
            }
        if (authenticator != null) builder.authenticator(authenticator)
        return builder.build()
    }

    fun createAuthApi(
        deviceFingerprintProvider: () -> String,
        sharedClient: OkHttpClient = createOkHttpClient(deviceFingerprintProvider)
    ): TelefamAuthApi {
        val moshi = Moshi.Builder().build()

        return Retrofit.Builder()
            .baseUrl(sanitizedBaseUrl())
            .client(sharedClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TelefamAuthApi::class.java)
    }
}
