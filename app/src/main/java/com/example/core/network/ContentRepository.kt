package com.example.core.network

import com.example.core.model.ContentType
import com.example.core.model.ModLoaderType
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.future.future
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CompletableFuture

/**
 * Единый сетевой и кэширующий слой для Modrinth v2 и CurseForge Core API v1.
 * Поддерживает:
 * - Kotlin Coroutines + Flow (и Java-совместимые CompletableFuture обёртки).
 * - Двухуровневое TTL-кэширование (RAM LRU + Room SQLite) с офлайн-фолбеком.
 * - Автоматическую проверку совместимости модлоадеров (Fabric/Forge/NeoForge/Quilt).
 * - Полное рекурсивное разрешение зависимостей и пакетную загрузку с SHA-1.
 */
class ContentRepository(
    private val cacheManager: ContentCacheManager,
    private val modrinthApi: ModrinthApi = NetworkModule.modrinthApi,
    private val curseForgeApi: CurseForgeApi = NetworkModule.curseForgeApi
) {
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val projectListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, UnifiedProject::class.java)
        NetworkModule.moshi.adapter<List<UnifiedProject>>(type)
    }
    private val projectAdapter by lazy {
        NetworkModule.moshi.adapter(UnifiedProject::class.java)
    }
    private val versionListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, UnifiedVersion::class.java)
        NetworkModule.moshi.adapter<List<UnifiedVersion>>(type)
    }

    val cacheStats: Flow<CacheStats> = cacheManager.cacheStats

    val isCurseForgeConfigured: Boolean
        get() = NetworkModule.isCurseForgeKeyConfigured

    suspend fun pruneExpiredCache(): Int = cacheManager.pruneExpired()

    suspend fun clearAllCache() = cacheManager.clearAll()

    suspend fun search(
        query: String,
        provider: ContentProvider,
        contentType: ContentType,
        mcVersion: String? = null,
        loader: ModLoaderType? = null,
        forceRefresh: Boolean = false
    ): Result<SearchBatchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val warnings = mutableListOf<String>()
            var servedFromCache = false
            var maxCacheAge = 0L

            val results = coroutineScope {
                val modrinthDeferred = if (provider == ContentProvider.ALL || provider == ContentProvider.MODRINTH) {
                    async {
                        runCatching {
                            searchModrinthCached(query, contentType, mcVersion, loader, forceRefresh)
                        }
                    }
                } else null

                val curseForgeDeferred = if (provider == ContentProvider.ALL || provider == ContentProvider.CURSEFORGE) {
                    if (isCurseForgeConfigured) {
                        async {
                            runCatching {
                                searchCurseForgeCached(query, contentType, mcVersion, loader, forceRefresh)
                            }
                        }
                    } else {
                        warnings += "Для CurseForge добавьте CURSEFORGE_API_KEY в панели Secrets (AI Studio)"
                        null
                    }
                } else null

                val combined = mutableListOf<UnifiedProject>()

                modrinthDeferred?.await()?.onSuccess { cached ->
                    combined += cached.value.map { it.copy(fromCache = cached.fromCache) }
                    if (cached.fromCache) servedFromCache = true
                    if (cached.isStaleFallback) warnings += "Modrinth: показан офлайн-кэш"
                    maxCacheAge = maxOf(maxCacheAge, cached.ageSeconds)
                }?.onFailure { err ->
                    warnings += "Modrinth: ${err.localizedMessage ?: "ошибка сети"}"
                }

                curseForgeDeferred?.await()?.onSuccess { cached ->
                    combined += cached.value.map { it.copy(fromCache = cached.fromCache) }
                    if (cached.fromCache) servedFromCache = true
                    if (cached.isStaleFallback) warnings += "CurseForge: показан офлайн-кэш"
                    maxCacheAge = maxOf(maxCacheAge, cached.ageSeconds)
                }?.onFailure { err ->
                    warnings += "CurseForge: ${err.localizedMessage ?: "ошибка API"}"
                }

                // Если оба провайдера упали и список пуст — пробрасываем ошибку
                if (combined.isEmpty() && warnings.isNotEmpty() &&
                    (provider != ContentProvider.CURSEFORGE || isCurseForgeConfigured)
                ) {
                    throw IllegalStateException(warnings.joinToString(" • "))
                }

                combined
                    .distinctBy { "${it.provider}:${it.slug.lowercase()}" }
                    .sortedByDescending { it.downloads }
            }

            SearchBatchResult(
                items = results,
                servedFromCache = servedFromCache,
                cacheAgeSeconds = maxCacheAge,
                warnings = warnings
            )
        }
    }

    suspend fun resolveDependencies(
        project: UnifiedProject,
        targetMcVersion: String,
        targetLoader: ModLoaderType,
        installedProjectIds: Set<String>
    ): Result<DependencyResolutionPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = DependencyResolver(
                fetchProject = { provider, projectId -> fetchProjectCached(provider, projectId) },
                fetchVersions = { provider, projectId, mcVer, loaderSlug ->
                    fetchVersionsCached(provider, projectId, mcVer, loaderSlug, forceRefresh = false)
                }
            )
            resolver.resolvePlan(
                rootProject = project,
                targetMcVersion = targetMcVersion,
                targetLoader = targetLoader,
                installedProjectIds = installedProjectIds
            )
        }
    }

    /**
     * Пакетно загружает выбранные элементы плана зависимостей с проверкой SHA-1
     * и возвращает реактивный Flow<DownloadProgress>.
     */
    fun downloadResolvedItems(
        items: List<ResolvedInstallItem>,
        targetDir: File,
        verifySha1: Boolean = true,
        onLog: (String) -> Unit = {}
    ): Flow<DownloadProgress> = flow {
        targetDir.mkdirs()
        val pending = items.filterNot { it.alreadyInstalled }
        if (pending.isEmpty()) {
            emit(
                DownloadProgress(
                    stage = "Все зависимости уже установлены",
                    currentFile = "—",
                    completedFiles = 0,
                    totalFiles = 0,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    isCompleted = true
                )
            )
            return@flow
        }

        val totalBytes = pending.sumOf { it.version.fileSize.coerceAtLeast(1L) }
        var downloadedBytes = 0L
        var completed = 0

        for (item in pending) {
            val dest = File(targetDir, item.version.fileName)
            emit(
                DownloadProgress(
                    stage = "Загрузка зависимостей (${item.project.providerEnum.badge})",
                    currentFile = item.version.fileName,
                    completedFiles = completed,
                    totalFiles = pending.size,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes
                )
            )

            onLog("[${item.project.provider}] Загрузка ${item.version.fileName} (${item.relation.displayName})")
            downloadFile(item.version.downloadUrl, dest) { delta -> downloadedBytes += delta }

            val shaOk = if (verifySha1 && item.version.sha1.isNotBlank()) {
                val actual = MojangDownloadRepository.computeSha1(dest)
                val match = actual.equals(item.version.sha1, ignoreCase = true)
                onLog(if (match) "[SHA-1] OK: ${item.version.fileName}" else "[SHA-1] MISMATCH: ${item.version.fileName}")
                match
            } else true

            completed++
            emit(
                DownloadProgress(
                    stage = if (shaOk) "Проверка SHA-1 пройдена" else "Предупреждение SHA-1",
                    currentFile = item.version.fileName,
                    completedFiles = completed,
                    totalFiles = pending.size,
                    downloadedBytes = downloadedBytes.coerceAtMost(totalBytes),
                    totalBytes = totalBytes,
                    sha1Verified = shaOk
                )
            )
        }

        emit(
            DownloadProgress(
                stage = "Установка завершена",
                currentFile = pending.last().version.fileName,
                completedFiles = pending.size,
                totalFiles = pending.size,
                downloadedBytes = totalBytes,
                totalBytes = totalBytes,
                sha1Verified = verifySha1,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    // ---- Java-совместимые обёртки (CompletableFuture) ----
    fun searchAsync(
        query: String,
        provider: ContentProvider,
        contentType: ContentType,
        mcVersion: String?,
        loader: ModLoaderType?,
        forceRefresh: Boolean
    ): CompletableFuture<Result<SearchBatchResult>> = bridgeScope.future {
        search(query, provider, contentType, mcVersion, loader, forceRefresh)
    }

    fun resolveDependenciesAsync(
        project: UnifiedProject,
        targetMcVersion: String,
        targetLoader: ModLoaderType,
        installedProjectIds: Set<String>
    ): CompletableFuture<Result<DependencyResolutionPlan>> = bridgeScope.future {
        resolveDependencies(project, targetMcVersion, targetLoader, installedProjectIds)
    }

    // ---- Приватные кэшируемые запросы ----
    private suspend fun searchModrinthCached(
        query: String,
        contentType: ContentType,
        mcVersion: String?,
        loader: ModLoaderType?,
        forceRefresh: Boolean
    ): CachedValue<List<UnifiedProject>> {
        val loaderSlug = if (contentType == ContentType.MOD && loader != null && loader != ModLoaderType.VANILLA && loader != ModLoaderType.OPTIFINE) {
            loader.modrinthSlug
        } else null
        val key = "MODRINTH:SEARCH:${contentType.projectType}:${loaderSlug ?: "any"}:${mcVersion ?: "any"}:${query.trim().lowercase()}"

        return cacheManager.getOrFetch(
            cacheKey = key,
            provider = "MODRINTH",
            endpointType = "SEARCH",
            ttlMs = ContentCacheManager.TTL_SEARCH_MS,
            adapter = projectListAdapter,
            forceRefresh = forceRefresh
        ) {
            val facets = mutableListOf("[\"project_type:${contentType.projectType}\"]")
            if (!mcVersion.isNullOrBlank()) facets += "[\"versions:$mcVersion\"]"
            if (!loaderSlug.isNullOrBlank()) facets += "[\"categories:$loaderSlug\"]"
            modrinthApi.searchProjects(
                query = query.trim(),
                facets = "[${facets.joinToString(",")}]"
            ).hits.map { hit ->
                val inferredLoaders = hit.categories.filter {
                    it.lowercase() in setOf("fabric", "forge", "neoforge", "quilt")
                }
                UnifiedProject(
                    id = hit.projectId,
                    provider = ContentProvider.MODRINTH.name,
                    title = hit.title,
                    slug = hit.slug,
                    author = hit.author,
                    description = hit.description,
                    projectType = hit.projectType,
                    downloads = hit.downloads,
                    iconUrl = hit.iconUrl,
                    gameVersions = hit.gameVersions,
                    loaders = inferredLoaders
                )
            }
        }
    }

    private suspend fun searchCurseForgeCached(
        query: String,
        contentType: ContentType,
        mcVersion: String?,
        loader: ModLoaderType?,
        forceRefresh: Boolean
    ): CachedValue<List<UnifiedProject>> {
        val loaderId = if (contentType == ContentType.MOD) CurseForgeConstants.loaderIdFor(loader?.modrinthSlug) else null
        val key = "CURSEFORGE:SEARCH:${contentType.projectType}:${loaderId ?: 0}:${mcVersion ?: "any"}:${query.trim().lowercase()}"

        return cacheManager.getOrFetch(
            cacheKey = key,
            provider = "CURSEFORGE",
            endpointType = "SEARCH",
            ttlMs = ContentCacheManager.TTL_SEARCH_MS,
            adapter = projectListAdapter,
            forceRefresh = forceRefresh
        ) {
            curseForgeApi.searchMods(
                classId = CurseForgeConstants.classIdFor(contentType.projectType),
                query = query.trim().takeIf { it.isNotBlank() },
                gameVersion = mcVersion?.takeIf { it.isNotBlank() },
                modLoaderType = loaderId
            ).data.map { mod -> mod.toUnifiedProject(contentType.projectType) }
        }
    }

    private suspend fun fetchProjectCached(
        provider: String,
        projectId: String
    ): CachedValue<UnifiedProject>? {
        val key = "$provider:PROJECT:$projectId"
        return cacheManager.getOrFetch(
            cacheKey = key,
            provider = provider,
            endpointType = "PROJECT",
            ttlMs = ContentCacheManager.TTL_PROJECT_MS,
            adapter = projectAdapter
        ) {
            if (provider == ContentProvider.CURSEFORGE.name) {
                val modId = projectId.toIntOrNull()
                    ?: throw IllegalArgumentException("Некорректный CurseForge modId: $projectId")
                curseForgeApi.getMod(modId).data.toUnifiedProject("mod")
            } else {
                val detail = modrinthApi.getProject(projectId)
                UnifiedProject(
                    id = detail.id,
                    provider = ContentProvider.MODRINTH.name,
                    title = detail.title,
                    slug = detail.slug,
                    author = "Modrinth",
                    description = detail.description,
                    projectType = detail.project_type,
                    downloads = detail.downloads,
                    iconUrl = detail.icon_url,
                    gameVersions = detail.game_versions,
                    loaders = detail.loaders
                )
            }
        }
    }

    private suspend fun fetchVersionsCached(
        provider: String,
        projectId: String,
        mcVersion: String?,
        loaderSlug: String?,
        forceRefresh: Boolean
    ): CachedValue<List<UnifiedVersion>> {
        val key = "$provider:VERSIONS:$projectId:${mcVersion ?: "any"}:${loaderSlug ?: "any"}"
        return cacheManager.getOrFetch(
            cacheKey = key,
            provider = provider,
            endpointType = "VERSIONS",
            ttlMs = ContentCacheManager.TTL_VERSIONS_MS,
            adapter = versionListAdapter,
            forceRefresh = forceRefresh
        ) {
            if (provider == ContentProvider.CURSEFORGE.name) {
                val modId = projectId.toIntOrNull()
                    ?: throw IllegalArgumentException("Некорректный CurseForge modId: $projectId")
                val loaderId = CurseForgeConstants.loaderIdFor(loaderSlug)
                val files = curseForgeApi.getModFiles(
                    modId = modId,
                    gameVersion = mcVersion,
                    modLoaderType = loaderId
                ).data.ifEmpty {
                    curseForgeApi.getModFiles(modId = modId, gameVersion = null, modLoaderType = null).data
                }
                files.mapNotNull { file ->
                    val url = file.downloadUrl ?: return@mapNotNull null
                    val loaderTags = file.gameVersions.map { it.lowercase() }
                        .filter { it in setOf("fabric", "forge", "neoforge", "quilt") }
                    val mcTags = file.gameVersions.filter { it.firstOrNull()?.isDigit() == true }
                    val deps = file.dependencies.mapNotNull { dep ->
                        val rel = when (dep.relationType) {
                            3 -> DependencyRelation.REQUIRED
                            2 -> DependencyRelation.OPTIONAL
                            1 -> DependencyRelation.EMBEDDED
                            5 -> DependencyRelation.INCOMPATIBLE
                            else -> null
                        } ?: return@mapNotNull null
                        UnifiedDependency(
                            projectId = dep.modId.toString(),
                            relation = rel.name
                        )
                    }
                    UnifiedVersion(
                        id = file.id.toString(),
                        projectId = projectId,
                        provider = ContentProvider.CURSEFORGE.name,
                        name = file.displayName.ifBlank { file.fileName },
                        versionNumber = file.displayName.ifBlank { file.fileName },
                        gameVersions = mcTags,
                        loaders = loaderTags,
                        fileName = file.fileName,
                        downloadUrl = url,
                        fileSize = file.fileLength,
                        sha1 = file.sha1Hash,
                        dependencies = deps
                    )
                }
            } else {
                val strictVersions = modrinthApi.getProjectVersions(
                    projectId = projectId,
                    gameVersions = mcVersion?.takeIf { it.isNotBlank() }?.let { "[\"$it\"]" },
                    loaders = loaderSlug?.takeIf { it.isNotBlank() && it != "vanilla" && it != "optifine" }?.let { "[\"$it\"]" }
                )
                // Если строгое совпадение пустое — забираем все версии, чтобы CompatibilityChecker точно объяснил причину!
                val allVersions = strictVersions.ifEmpty {
                    modrinthApi.getProjectVersions(projectId = projectId, gameVersions = null, loaders = null)
                }
                allVersions.mapNotNull { ver ->
                    val file = ver.files.firstOrNull { it.primary } ?: ver.files.firstOrNull() ?: return@mapNotNull null
                    val deps = ver.dependencies.mapNotNull { dep ->
                        val depId = dep.projectId ?: return@mapNotNull null
                        val rel = when (dep.dependencyType.lowercase()) {
                            "required" -> DependencyRelation.REQUIRED
                            "optional" -> DependencyRelation.OPTIONAL
                            "embedded" -> DependencyRelation.EMBEDDED
                            "incompatible" -> DependencyRelation.INCOMPATIBLE
                            else -> DependencyRelation.OPTIONAL
                        }
                        UnifiedDependency(
                            projectId = depId,
                            versionId = dep.versionId,
                            relation = rel.name
                        )
                    }
                    UnifiedVersion(
                        id = ver.id,
                        projectId = ver.projectId,
                        provider = ContentProvider.MODRINTH.name,
                        name = ver.name,
                        versionNumber = ver.versionNumber,
                        gameVersions = ver.gameVersions,
                        loaders = ver.loaders,
                        fileName = file.filename,
                        downloadUrl = file.url,
                        fileSize = file.size,
                        sha1 = file.hashes.sha1,
                        dependencies = deps
                    )
                }
            }
        }
    }

    private fun CurseForgeMod.toUnifiedProject(projectType: String): UnifiedProject {
        val versions = latestFilesIndexes.map { it.gameVersion }.filter { it.isNotBlank() }.distinct()
        val loaders = latestFilesIndexes.mapNotNull { CurseForgeConstants.loaderSlugForId(it.modLoader) }.distinct()
        return UnifiedProject(
            id = id.toString(),
            provider = ContentProvider.CURSEFORGE.name,
            title = name,
            slug = slug,
            author = authors.firstOrNull()?.name ?: "CurseForge",
            description = summary,
            projectType = projectType,
            downloads = downloadCount,
            iconUrl = logo?.thumbnailUrl ?: logo?.url,
            gameVersions = versions,
            loaders = loaders
        )
    }

    private fun downloadFile(url: String, dest: File, onBytes: (Long) -> Unit) {
        dest.parentFile?.mkdirs()
        val request = Request.Builder().url(url).build()
        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code} для $url")
            val body = response.body ?: throw IllegalStateException("Пустой ответ от $url")
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }
}
