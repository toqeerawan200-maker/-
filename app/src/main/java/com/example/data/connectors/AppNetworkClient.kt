package com.example.data.connectors

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared singleton OkHttpClient instances with connection pooling and tight timeouts
 * so library APIs (Al-Jami', Shamela, Turath, MCP) reuse sockets cleanly without thread/RAM overhead.
 */
object AppNetworkClient {
    val fastApiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4500, TimeUnit.MILLISECONDS)
            .writeTimeout(4000, TimeUnit.MILLISECONDS)
            .callTimeout(6000, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val mcpClient: OkHttpClient by lazy {
        fastApiClient.newBuilder()
            .connectTimeout(3000, TimeUnit.MILLISECONDS)
            .readTimeout(7000, TimeUnit.MILLISECONDS)
            .callTimeout(9000, TimeUnit.MILLISECONDS)
            .build()
    }

    val downloadClient: OkHttpClient by lazy {
        fastApiClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .build()
    }
}
