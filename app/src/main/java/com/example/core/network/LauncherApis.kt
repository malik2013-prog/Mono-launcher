package com.example.core.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface MojangMetaApi {
    @GET("mc/game/version_manifest_v2.json")
    suspend fun getVersionManifest(): VersionManifestV2

    @GET
    suspend fun getVersionDetail(@Url url: String): MojangVersionDetail

    @GET
    suspend fun getAssetIndex(@Url url: String): AssetIndexManifest
}

interface ModrinthApi {
    @GET("search")
    suspend fun searchProjects(
        @Query("query") query: String,
        @Query("facets") facets: String,
        @Query("index") index: String = "downloads",
        @Query("limit") limit: Int = 25,
        @Query("offset") offset: Int = 0
    ): ModrinthSearchResponse

    @GET("project/{id}/version")
    suspend fun getProjectVersions(
        @Path("id") projectId: String,
        @Query("game_versions") gameVersions: String? = null,
        @Query("loaders") loaders: String? = null
    ): List<ModrinthVersion>
}

object NetworkModule {
    const val USER_AGENT = "MonolithLauncher/1.0 (Android; Minecraft Java Edition)"

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(req)
            }
            .addInterceptor(logging)
            .build()
    }

    val mojangApi: MojangMetaApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://piston-meta.mojang.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MojangMetaApi::class.java)
    }

    val modrinthApi: ModrinthApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.modrinth.com/v2/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ModrinthApi::class.java)
    }
}
