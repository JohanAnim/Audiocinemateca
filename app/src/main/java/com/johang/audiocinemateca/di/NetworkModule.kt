package com.johang.audiocinemateca.di

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.johang.audiocinemateca.data.remote.AuthService
import com.johang.audiocinemateca.data.remote.GithubApiService
import com.johang.audiocinemateca.data.remote.ProgressInterceptor
import com.johang.audiocinemateca.data.remote.interceptor.GzipInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import com.johang.audiocinemateca.data.model.Movie
import com.johang.audiocinemateca.data.model.MovieTypeAdapter
import com.johang.audiocinemateca.data.model.ShortFilm
import com.johang.audiocinemateca.data.model.ShortFilmTypeAdapter
import com.johang.audiocinemateca.data.model.Documentary
import com.johang.audiocinemateca.data.model.DocumentaryTypeAdapter
import com.johang.audiocinemateca.data.model.Serie
import com.johang.audiocinemateca.data.model.SerieTypeAdapter
import com.johang.audiocinemateca.data.local.SharedPreferencesManager
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://audiocinemateca.com/"
    private const val GITHUB_API_BASE_URL = "https://api.github.com/"

    @Provides
    @Singleton
    fun provideOfflineModeInterceptor(sharedPreferencesManager: SharedPreferencesManager): OfflineModeInterceptor {
        return OfflineModeInterceptor(sharedPreferencesManager)
    }

    private fun userAgentInterceptor(): okhttp3.Interceptor = okhttp3.Interceptor { chain ->
        val original = chain.request()
        val request = if (original.header("User-Agent") == null) {
            original.newBuilder()
                .header("User-Agent", "Audiocinemateca-Android/3.4")
                .build()
        } else {
            original
        }
        chain.proceed(request)
    }

    @Provides
    @Singleton
    @Named("AudiocinematecaClient")
    fun provideOkHttpClient(
        offlineModeInterceptor: OfflineModeInterceptor,
        authInterceptor: com.johang.audiocinemateca.data.remote.interceptor.AuthInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor())
            .addInterceptor(GzipInterceptor())
            .addInterceptor(offlineModeInterceptor)
            .addInterceptor(authInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    @Named("GithubClient")
    fun provideGithubOkHttpClient(offlineModeInterceptor: OfflineModeInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(offlineModeInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideAuthInterceptor(sharedPreferencesManager: SharedPreferencesManager): com.johang.audiocinemateca.data.remote.interceptor.AuthInterceptor {
        return com.johang.audiocinemateca.data.remote.interceptor.AuthInterceptor(sharedPreferencesManager)
    }

    @Provides
    @Singleton
    @DownloadClient
    fun provideDownloadOkHttpClient(
        authInterceptor: com.johang.audiocinemateca.data.remote.interceptor.AuthInterceptor,
        offlineModeInterceptor: OfflineModeInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
            .addInterceptor(userAgentInterceptor())
            .addInterceptor(authInterceptor)
            .addInterceptor(offlineModeInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideProgressListener(): MutableStateFlow<Int> = MutableStateFlow(0)


    @Provides
    @Singleton
    fun provideGson(): Gson {
        return GsonBuilder()
            .setLenient()
            .registerTypeAdapter(Movie::class.java, MovieTypeAdapter())
            .registerTypeAdapter(ShortFilm::class.java, ShortFilmTypeAdapter())
            .registerTypeAdapter(Documentary::class.java, DocumentaryTypeAdapter())
            .registerTypeAdapter(Serie::class.java, SerieTypeAdapter())
            .create()
    }

    @Provides
    @Singleton
    @Named("AudiocinematecaRetrofit")
    fun provideRetrofit(@Named("AudiocinematecaClient") okHttpClient: OkHttpClient, gson: Gson): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    @Provides
    @Singleton
    @Named("GithubRetrofit")
    fun provideGithubRetrofit(@Named("GithubClient") okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(GITHUB_API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    @Named("GoogleAiClient")
    fun provideGoogleAiOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    @Named("GoogleAiRetrofit")
    fun provideGoogleAiRetrofit(@Named("GoogleAiClient") okHttpClient: OkHttpClient): Retrofit {
        // Gson dedicado para Google AI: NO serializa campos null.
        // Esto es CRÍTICO porque la API de Gemini rechaza campos inesperados como
        // "thought": null, "thought_signature": null, "thinking_config": null, etc.
        val googleAiGson = GsonBuilder()
            .setLenient()
            .create() // Sin serializeNulls() = excluye nulls por defecto
        return Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(googleAiGson))
            .build()
    }

    @Provides
    @Singleton
    fun provideGoogleAiApiService(@Named("GoogleAiRetrofit") retrofit: Retrofit): com.johang.audiocinemateca.data.remote.ai.GoogleAiApiService {
        return retrofit.create(com.johang.audiocinemateca.data.remote.ai.GoogleAiApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAuthService(@Named("AudiocinematecaRetrofit") retrofit: Retrofit): AuthService {
        return retrofit.create(AuthService::class.java)
    }

    @Provides
    @Singleton
    fun provideGithubApiService(@Named("GithubRetrofit") retrofit: Retrofit): GithubApiService {
        return retrofit.create(GithubApiService::class.java)
    }
}