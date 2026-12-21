package com.nexapremium.di

import com.nexapremium.data.api.NexaApiService
import com.nexapremium.data.api.NexaHeaderInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://movie-box-gray-iota.vercel.app/"

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.HEADERS
        }
        val customDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                return try {
                    val addresses = Dns.SYSTEM.lookup(hostname)
                    val isSinkholed = addresses.any { it.hostAddress?.startsWith("64.29.") == true }
                    if (isSinkholed && hostname.contains("vercel.app")) {
                        listOf(InetAddress.getByName("76.76.21.21"))
                    } else {
                        addresses
                    }
                } catch (e: Exception) {
                    if (hostname.contains("vercel.app")) {
                        listOf(InetAddress.getByName("76.76.21.21"))
                    } else {
                        throw e
                    }
                }
            }
        }
        return OkHttpClient.Builder()
            .dns(customDns)
            .addInterceptor(NexaHeaderInterceptor())
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideNexaApiService(retrofit: Retrofit): NexaApiService {
        return retrofit.create(NexaApiService::class.java)
    }
}
