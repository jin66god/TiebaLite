package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.api.retrofit.NullOnEmptyConverterFactory
import com.huanchengfly.tieba.post.api.retrofit.adapter.DeferredCallAdapterFactory
import com.huanchengfly.tieba.post.api.retrofit.converter.gson.GsonConverterFactory
import com.huanchengfly.tieba.post.api.retrofit.interceptors.CommonHeaderInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interfaces.LiteApiInterface
import com.huanchengfly.tieba.post.utils.HttpClients
import retrofit2.Retrofit

object LiteApi {
    val instance: LiteApiInterface by lazy {
        Retrofit.Builder()
            .baseUrl("https://github.com/")
            .addCallAdapterFactory(DeferredCallAdapterFactory())
            .addConverterFactory(NullOnEmptyConverterFactory())
            .addConverterFactory(GsonConverterFactory.create())
            .client(HttpClients.shared.newBuilder().apply {
                addInterceptor(
                    CommonHeaderInterceptor(
                        Header.USER_AGENT to { System.getProperty("http.agent") },
                    )
                )
            }.build())
            .build()
            .create(LiteApiInterface::class.java)
    }
}
