package com.example.core.network

import com.example.core.model.ModLoaderType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

/**
 * Рекурсивный асинхронный резолвер дерева зависимостей для Modrinth и CurseForge.
 * - Использует Kotlin Coroutines + Semaphore(4) для параллельных запросов без превышения rate-limit.
 * - Предотвращает циклы (visited-set) и ограничивает максимальную глубину обхода.
 * - Проверяет каждую зависимость через ModLoaderCompatibilityChecker.
 * - Помечает уже установленные моды и фиксирует несовместимые конфликты.
 */
class DependencyResolver(
    private val fetchProject: suspend (provider: String, projectId: String) -> CachedValue<UnifiedProject>?,
    private val fetchVersions: suspend (
        provider: String,
        projectId: String,
        mcVersion: String?,
        loaderSlug: String?
    ) -> CachedValue<List<UnifiedVersion>>
) {
    suspend fun resolvePlan(
        rootProject: UnifiedProject,
        targetMcVersion: String,
        targetLoader: ModLoaderType,
        installedProjectIds: Set<String>,
        maxDepth: Int = 3
    ): DependencyResolutionPlan = coroutineScope {
        val semaphore = Semaphore(4)
        var cacheHits = if (rootProject.fromCache) 1 else 0

        val rootVersionsCached = fetchVersions(
            rootProject.provider,
            rootProject.id,
            targetMcVersion,
            targetLoader.modrinthSlug
        )
        if (rootVersionsCached.fromCache) cacheHits++

        val rootPick = ModLoaderCompatibilityChecker.pickBestVersion(
            versions = rootVersionsCached.value,
            projectType = rootProject.projectType,
            targetMcVersion = targetMcVersion,
            targetLoader = targetLoader
        ) ?: throw IllegalStateException(
            "Не найдены доступные файлы для «${rootProject.title}» (${rootProject.provider})"
        )

        val rootItem = ResolvedInstallItem(
            project = rootProject,
            version = rootPick.first,
            compatibility = rootPick.second,
            relation = DependencyRelation.REQUIRED,
            alreadyInstalled = rootProject.id in installedProjectIds,
            selectedByDefault = true
        )

        val visited = Collections.synchronizedSet(mutableSetOf(nodeKey(rootProject.provider, rootProject.id)))
        val requiredMap = Collections.synchronizedMap(LinkedHashMap<String, ResolvedInstallItem>())
        val optionalMap = Collections.synchronizedMap(LinkedHashMap<String, ResolvedInstallItem>())
        val incompatibleWarnings = Collections.synchronizedList(mutableListOf<String>())
        val compatibilityNotes = Collections.synchronizedList(mutableListOf<String>())

        if (rootItem.compatibility.level == CompatibilityLevel.BRIDGE_COMPATIBLE ||
            rootItem.compatibility.level == CompatibilityLevel.VERSION_PARTIAL
        ) {
            compatibilityNotes += "${rootProject.title}: ${rootItem.compatibility.reason}"
        }

        suspend fun walkDependencies(parentVersion: UnifiedVersion, provider: String, depth: Int) {
            if (depth > maxDepth || parentVersion.dependencies.isEmpty()) return

            // Сначала проверяем несовместимые конфликты
            parentVersion.dependencies
                .filter { it.relationEnum == DependencyRelation.INCOMPATIBLE }
                .forEach { dep ->
                    if (dep.projectId in installedProjectIds) {
                        val depProj = runCatching { fetchProject(provider, dep.projectId)?.value }.getOrNull()
                        val label = depProj?.title ?: "ID ${dep.projectId}"
                        incompatibleWarnings += "Конфликт с установленным модом: $label"
                    }
                }

            val candidates = parentVersion.dependencies.filter {
                it.relationEnum == DependencyRelation.REQUIRED || it.relationEnum == DependencyRelation.OPTIONAL
            }

            val childrenToRecurse = candidates.map { dep ->
                async {
                    val key = nodeKey(provider, dep.projectId)
                    if (!visited.add(key)) return@async null

                    semaphore.withPermit {
                        val projCached = runCatching { fetchProject(provider, dep.projectId) }.getOrNull()
                            ?: return@withPermit null
                        if (projCached.fromCache) cacheHits++
                        val depProject = projCached.value

                        val verCached = runCatching {
                            fetchVersions(provider, dep.projectId, targetMcVersion, targetLoader.modrinthSlug)
                        }.getOrNull() ?: return@withPermit null
                        if (verCached.fromCache) cacheHits++

                        val picked = ModLoaderCompatibilityChecker.pickBestVersion(
                            versions = verCached.value,
                            projectType = depProject.projectType,
                            targetMcVersion = targetMcVersion,
                            targetLoader = targetLoader
                        ) ?: return@withPermit null

                        val item = ResolvedInstallItem(
                            project = depProject,
                            version = picked.first,
                            compatibility = picked.second,
                            relation = dep.relationEnum,
                            alreadyInstalled = dep.projectId in installedProjectIds,
                            selectedByDefault = dep.relationEnum == DependencyRelation.REQUIRED &&
                                dep.projectId !in installedProjectIds
                        )

                        if (dep.relationEnum == DependencyRelation.REQUIRED) {
                            requiredMap[key] = item
                            if (item.compatibility.level == CompatibilityLevel.BRIDGE_COMPATIBLE ||
                                item.compatibility.level == CompatibilityLevel.VERSION_PARTIAL
                            ) {
                                compatibilityNotes += "${depProject.title}: ${item.compatibility.reason}"
                            }
                            picked.first
                        } else {
                            optionalMap[key] = item
                            null
                        }
                    }
                }
            }.awaitAll().filterNotNull()

            // Рекурсивный обход обязательных подзависимостей
            childrenToRecurse.forEach { childVersion ->
                walkDependencies(childVersion, provider, depth + 1)
            }
        }

        walkDependencies(rootPick.first, rootProject.provider, depth = 1)

        DependencyResolutionPlan(
            rootItem = rootItem,
            requiredItems = requiredMap.values.toList(),
            optionalItems = optionalMap.values.toList(),
            incompatibleWarnings = incompatibleWarnings.distinct(),
            compatibilityNotes = compatibilityNotes.distinct(),
            resolvedFromCacheCount = cacheHits
        )
    }

    private fun nodeKey(provider: String, id: String): String = "$provider:$id"
}
