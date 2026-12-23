package com.example.core.network

import android.content.Context
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.File
import java.io.IOException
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

    @GET("project/{id}")
    suspend fun getProject(@Path("id") projectId: String): ModrinthProjectDetail

    @GET("projects")
    suspend fun getProjectsBatch(@Query("ids") idsJsonArray: String): List<ModrinthProjectDetail>

    @GET("project/{id}/version")
    suspend fun getProjectVersions(
        @Path("id") projectId: String,
        @Query("game_versions") gameVersions: String? = null,
        @Query("loaders") loaders: String? = null
    ): List<ModrinthVersion>

    @GET("version/{id}")
    suspend fun getVersion(@Path("id") versionId: String): ModrinthVersion
}

interface CurseForgeApi {
    @GET("mods/search")
    suspend fun searchMods(
        @Query("gameId") gameId: Int = CurseForgeConstants.MINECRAFT_GAME_ID,
        @Query("classId") classId: Int = CurseForgeConstants.CLASS_MODS,
        @Query("searchFilter") query: String? = null,
        @Query("gameVersion") gameVersion: String? = null,
        @Query("modLoaderType") modLoaderType: Int? = null,
        @Query("sortField") sortField: Int = 2, // 2 = Popularity, 6 = TotalDownloads
        @Query("sortOrder") sortOrder: String = "desc",
        @Query("pageSize") pageSize: Int = 20,
        @Query("index") index: Int = 0
    ): CurseForgeSearchResponse

    @GET("mods/{modId}")
    suspend fun getMod(@Path("modId") modId: Int): CurseForgeModResponse

    @POST("mods")
    suspend fun getModsBatch(@Body body: CurseForgeBatchModsRequest): CurseForgeBatchModsResponse

    @GET("mods/{modId}/files")
    suspend fun getModFiles(
        @Path("modId") modId: Int,
        @Query("gameVersion") gameVersion: String? = null,
        @Query("modLoaderType") modLoaderType: Int? = null,
        @Query("pageSize") pageSize: Int = 25
    ): CurseForgeFilesResponse

    @GET("mods/{modId}/files/{fileId}")
    suspend fun getModFile(
        @Path("modId") modId: Int,
        @Path("fileId") fileId: Int
    ): CurseForgeFileResponse
}

/**
 * Перехватчик автоматических повторов при HTTP 429 / 502 / 503 / 504
 * с экспоненциальной задержкой и поддержкой заголовка Retry-After.
 */
class RetryBackoffInterceptor(
    private val maxRetries: Int = 2,
    private val initialDelayMs: Long = 350L
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        var lastException: IOException? = null

        while (attempt <= maxRetries) {
            try {
                val response = chain.proceed(request)
                if (response.isSuccessful || (response.code !in RETRY_CODES) || attempt == maxRetries) {
                    return response
                }
                val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                val delayMs = retryAfterSec?.times(1000L)?.coerceAtMost(4000L)
                    ?: (initialDelayMs * (1L shl attempt))
                response.close()
                Thread.sleep(delayMs)
            } catch (e: IOException) {
                lastException = e
                if (attempt == maxRetries) throw e
                Thread.sleep(initialDelayMs * (1L shl attempt))
            }
            attempt++
        }
        throw lastException ?: IOException("Сбой сетевого запроса после $maxRetries попыток")
    }

    companion object {
        private val RETRY_CODES = setOf(429, 502, 503, 504)
    }
}

object NetworkModule {
    const val USER_AGENT = "MonolithLauncher/1.0 (Android; Minecraft Java Edition)"
    private const val HTTP_CACHE_SIZE_BYTES = 24L * 1024L * 1024L // 24 МБ
    private const val PLACEHOLDER_CF_KEY = "MY_CURSEFORGE_API_KEY"

    @Volatile
    private var httpCache: Cache? = null

    @Volatile
    private var cachedClient: OkHttpClient? = null

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val isCurseForgeKeyConfigured: Boolean
        get() {
            val key = curseForgeApiKey
            return key.isNotBlank() && key != PLACEHOLDER_CF_KEY
        }

    private val curseForgeApiKey: String
        get() = runCatching { BuildConfig.CURSEFORGE_API_KEY }.getOrDefault("")

    fun initHttpCache(context: Context) {
        if (httpCache != null) return
        synchronized(this) {
            if (httpCache == null) {
                val cacheDir = File(context.cacheDir, "monolith_http_cache").apply { mkdirs() }
                httpCache = Cache(cacheDir, HTTP_CACHE_SIZE_BYTES)
                cachedClient = null // пересоздать клиент с дисковым кэшем
            }
        }
    }

    val okHttpClient: OkHttpClient
        get() = cachedClient ?: synchronized(this) {
            cachedClient ?: buildOkHttpClient().also { cachedClient = it }
        }

    private fun buildOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .apply { httpCache?.let { cache(it) } }
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                if (original.url.host.contains("curseforge.com", ignoreCase = true) && curseForgeApiKey.isNotBlank()) {
                    builder.header("x-api-key", curseForgeApiKey)
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(RetryBackoffInterceptor())
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (chain.request().method == "GET" && response.header("Cache-Control").isNullOrBlank()) {
                    response.newBuilder()
                        .header("Cache-Control", "public, max-age=120")
                        .build()
                } else {
                    response
                }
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

    val curseForgeApi: CurseForgeApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.curseforge.com/v1/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CurseForgeApi::class.java)
    }
}
