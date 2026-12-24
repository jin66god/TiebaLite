package com.huanchengfly.tieba.post.utils

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 共享的 OkHttp 基础客户端：所有派生客户端都通过 [OkHttpClient.newBuilder]
 * 复用同一个连接池与调度线程池，仅按需覆盖拦截器与超时。
 */
object HttpClients {
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            .build()
    }
}
