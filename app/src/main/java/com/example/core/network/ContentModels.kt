package com.example.core.network

import com.squareup.moshi.JsonClass

enum class ContentProvider(val displayName: String, val badge: String) {
    ALL("Все", "ALL"),
    MODRINTH("Modrinth", "MR"),
    CURSEFORGE("CurseForge", "CF")
}

enum class DependencyRelation(val displayName: String) {
    REQUIRED("Обязательная"),
    OPTIONAL("Опциональная"),
    EMBEDDED("Встроенная"),
    INCOMPATIBLE("Несовместима")
}

enum class CompatibilityLevel(val label: String) {
    COMPATIBLE("Совместимо"),
    BRIDGE_COMPATIBLE("Совместимо (мост)"),
    VERSION_PARTIAL("Частично (ветка)"),
    LOADER_MISMATCH("Другой загрузчик"),
    VERSION_MISMATCH("Другая версия MC"),
    UNKNOWN("Не проверено")
}

data class CompatibilityReport(
    val level: CompatibilityLevel,
    val reason: String,
    val matchedLoader: String? = null,
    val matchedVersion: String? = null
) {
    val isBlocking: Boolean
        get() = level == CompatibilityLevel.LOADER_MISMATCH || level == CompatibilityLevel.VERSION_MISMATCH
}

@JsonClass(generateAdapter = true)
data class UnifiedProject(
    val id: String,
    val provider: String, // "MODRINTH" | "CURSEFORGE"
    val title: String,
    val slug: String,
    val author: String,
    val description: String,
    val projectType: String, // "mod" | "shader" | "resourcepack" | "modpack"
    val downloads: Long,
    val iconUrl: String? = null,
    val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val fromCache: Boolean = false
) {
    val providerEnum: ContentProvider
        get() = runCatching { ContentProvider.valueOf(provider) }.getOrDefault(ContentProvider.MODRINTH)
}

@JsonClass(generateAdapter = true)
data class UnifiedVersion(
    val id: String,
    val projectId: String,
    val provider: String,
    val name: String,
    val versionNumber: String,
    val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val fileName: String,
    val downloadUrl: String,
    val fileSize: Long = 0L,
    val sha1: String = "",
    val dependencies: List<UnifiedDependency> = emptyList()
)

@JsonClass(generateAdapter = true)
data class UnifiedDependency(
    val projectId: String,
    val versionId: String? = null,
    val relation: String // DependencyRelation.name
) {
    val relationEnum: DependencyRelation
        get() = runCatching { DependencyRelation.valueOf(relation) }.getOrDefault(DependencyRelation.OPTIONAL)
}

data class ResolvedInstallItem(
    val project: UnifiedProject,
    val version: UnifiedVersion,
    val compatibility: CompatibilityReport,
    val relation: DependencyRelation,
    val alreadyInstalled: Boolean = false,
    val selectedByDefault: Boolean = true
)

data class DependencyResolutionPlan(
    val rootItem: ResolvedInstallItem,
    val requiredItems: List<ResolvedInstallItem> = emptyList(),
    val optionalItems: List<ResolvedInstallItem> = emptyList(),
    val incompatibleWarnings: List<String> = emptyList(),
    val compatibilityNotes: List<String> = emptyList(),
    val resolvedFromCacheCount: Int = 0
) {
    val totalRequiredBytes: Long
        get() = (listOf(rootItem) + requiredItems)
            .filterNot { it.alreadyInstalled }
            .sumOf { it.version.fileSize }

    val hasBlockingConflict: Boolean
        get() = rootItem.compatibility.isBlocking ||
            incompatibleWarnings.isNotEmpty() ||
            requiredItems.any { !it.alreadyInstalled && it.compatibility.isBlocking }
}

data class SearchBatchResult(
    val items: List<UnifiedProject>,
    val servedFromCache: Boolean,
    val cacheAgeSeconds: Long = 0L,
    val warnings: List<String> = emptyList()
)

data class CacheStats(
    val totalEntries: Int = 0,
    val memoryEntries: Int = 0,
    val totalHits: Int = 0,
    val estimatedBytes: Long = 0L
)
