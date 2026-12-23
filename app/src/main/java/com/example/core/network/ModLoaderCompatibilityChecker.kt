package com.example.core.network

import com.example.core.model.ContentType
import com.example.core.model.ModLoaderType

/**
 * Автоматический анализатор совместимости модов, шейдеров и ресурспаков
 * с целевой версией Minecraft и выбранным модлоадером (Vanilla/Fabric/Forge/NeoForge/Quilt/OptiFine).
 */
object ModLoaderCompatibilityChecker {

    private val KNOWN_LOADERS = setOf("fabric", "forge", "neoforge", "quilt", "liteloader", "rift")

    fun checkProject(
        project: UnifiedProject,
        targetMcVersion: String,
        targetLoader: ModLoaderType
    ): CompatibilityReport {
        if (project.projectType == ContentType.RESOURCEPACK.projectType) {
            return checkVersionOnly(project.gameVersions, targetMcVersion, "Ресурспак")
        }
        if (project.projectType == ContentType.SHADER.projectType) {
            return checkVersionOnly(project.gameVersions, targetMcVersion, "Шейдерпак")
        }
        return evaluate(
            availableLoaders = project.loaders,
            availableVersions = project.gameVersions,
            targetMcVersion = targetMcVersion,
            targetLoader = targetLoader
        )
    }

    fun checkVersion(
        version: UnifiedVersion,
        projectType: String,
        targetMcVersion: String,
        targetLoader: ModLoaderType
    ): CompatibilityReport {
        if (projectType == ContentType.RESOURCEPACK.projectType) {
            return checkVersionOnly(version.gameVersions, targetMcVersion, "Ресурспак")
        }
        if (projectType == ContentType.SHADER.projectType) {
            return checkVersionOnly(version.gameVersions, targetMcVersion, "Шейдерпак")
        }
        return evaluate(
            availableLoaders = version.loaders,
            availableVersions = version.gameVersions,
            targetMcVersion = targetMcVersion,
            targetLoader = targetLoader
        )
    }

    /**
     * Подбирает наиболее подходящую версию файла из списка под целевой инстанс.
     */
    fun pickBestVersion(
        versions: List<UnifiedVersion>,
        projectType: String,
        targetMcVersion: String,
        targetLoader: ModLoaderType
    ): Pair<UnifiedVersion, CompatibilityReport>? {
        if (versions.isEmpty()) return null
        return versions
            .map { version ->
                val report = checkVersion(version, projectType, targetMcVersion, targetLoader)
                val score = when (report.level) {
                    CompatibilityLevel.COMPATIBLE -> 100
                    CompatibilityLevel.BRIDGE_COMPATIBLE -> 85
                    CompatibilityLevel.VERSION_PARTIAL -> 65
                    CompatibilityLevel.UNKNOWN -> 40
                    CompatibilityLevel.VERSION_MISMATCH -> 20
                    CompatibilityLevel.LOADER_MISMATCH -> 10
                }
                Triple(version, report, score)
            }
            .sortedByDescending { it.third }
            .firstOrNull()
            ?.let { it.first to it.second }
    }

    private fun checkVersionOnly(
        versions: List<String>,
        targetMcVersion: String,
        kindLabel: String
    ): CompatibilityReport {
        if (versions.isEmpty()) {
            return CompatibilityReport(
                level = CompatibilityLevel.COMPATIBLE,
                reason = "$kindLabel не зависит от загрузчика",
                matchedVersion = targetMcVersion
            )
        }
        if (versions.any { it.equals(targetMcVersion, ignoreCase = true) }) {
            return CompatibilityReport(
                level = CompatibilityLevel.COMPATIBLE,
                reason = "$kindLabel поддерживает $targetMcVersion",
                matchedVersion = targetMcVersion
            )
        }
        val branchMatch = versions.firstOrNull { isSameMinorBranch(it, targetMcVersion) }
        return if (branchMatch != null) {
            CompatibilityReport(
                level = CompatibilityLevel.VERSION_PARTIAL,
                reason = "Подходит для ветки $branchMatch (проверьте в игре)",
                matchedVersion = branchMatch
            )
        } else {
            CompatibilityReport(
                level = CompatibilityLevel.VERSION_MISMATCH,
                reason = "Не указана поддержка $targetMcVersion"
            )
        }
    }

    private fun evaluate(
        availableLoaders: List<String>,
        availableVersions: List<String>,
        targetMcVersion: String,
        targetLoader: ModLoaderType
    ): CompatibilityReport {
        val normLoaders = availableLoaders.map { it.lowercase() }.filter { it in KNOWN_LOADERS }.toSet()
        val targetSlug = targetLoader.modrinthSlug.lowercase()

        // Проверка случая Vanilla / OptiFine
        if (targetLoader == ModLoaderType.VANILLA || targetLoader == ModLoaderType.OPTIFINE) {
            if (normLoaders.isNotEmpty()) {
                return CompatibilityReport(
                    level = CompatibilityLevel.LOADER_MISMATCH,
                    reason = "Сборка на ${targetLoader.displayName} не поддерживает моды (${normLoaders.joinToString()})"
                )
            }
        }

        // 1. Проверка совместимости загрузчика
        val loaderMatch: String?
        val viaBridge: Boolean
        when {
            normLoaders.isEmpty() -> {
                loaderMatch = null
                viaBridge = false
            }
            targetSlug in normLoaders -> {
                loaderMatch = targetSlug
                viaBridge = false
            }
            targetLoader == ModLoaderType.QUILT && "fabric" in normLoaders -> {
                loaderMatch = "fabric"
                viaBridge = true
            }
            targetLoader == ModLoaderType.NEOFORGE && targetMcVersion == "1.20.1" && "forge" in normLoaders -> {
                loaderMatch = "forge"
                viaBridge = true
            }
            else -> {
                return CompatibilityReport(
                    level = CompatibilityLevel.LOADER_MISMATCH,
                    reason = "Требуется ${normLoaders.joinToString(" / ") { it.replaceFirstChar(Char::uppercase) }}, а сборка использует ${targetLoader.displayName}"
                )
            }
        }

        // 2. Проверка совместимости версии Minecraft
        val exactVersion = availableVersions.firstOrNull { it.equals(targetMcVersion, ignoreCase = true) }
        val branchVersion = if (exactVersion == null) {
            availableVersions.firstOrNull { isSameMinorBranch(it, targetMcVersion) }
        } else null

        if (availableVersions.isNotEmpty() && exactVersion == null && branchVersion == null) {
            return CompatibilityReport(
                level = CompatibilityLevel.VERSION_MISMATCH,
                reason = "Нет сборки для Minecraft $targetMcVersion (доступно: ${availableVersions.takeLast(3).joinToString(", ")})",
                matchedLoader = loaderMatch
            )
        }

        return when {
            exactVersion != null && loaderMatch != null && viaBridge -> CompatibilityReport(
                level = CompatibilityLevel.BRIDGE_COMPATIBLE,
                reason = "Работает через мост ${targetLoader.displayName} ↔ ${loaderMatch.replaceFirstChar(Char::uppercase)}",
                matchedLoader = loaderMatch,
                matchedVersion = exactVersion
            )
            exactVersion != null && loaderMatch != null -> CompatibilityReport(
                level = CompatibilityLevel.COMPATIBLE,
                reason = "Точное совпадение: $targetMcVersion • ${targetLoader.displayName}",
                matchedLoader = loaderMatch,
                matchedVersion = exactVersion
            )
            branchVersion != null -> CompatibilityReport(
                level = CompatibilityLevel.VERSION_PARTIAL,
                reason = "Ветка $branchVersion близка к $targetMcVersion",
                matchedLoader = loaderMatch,
                matchedVersion = branchVersion
            )
            else -> CompatibilityReport(
                level = CompatibilityLevel.UNKNOWN,
                reason = "Загрузчик или версия не указаны в манифесте API",
                matchedLoader = loaderMatch,
                matchedVersion = exactVersion
            )
        }
    }

    /**
     * Проверяет совпадение ветки major.minor (например, 1.21.4 и 1.21.1 -> true).
     */
    fun isSameMinorBranch(versionA: String, versionB: String): Boolean {
        val partsA = versionA.split(".")
        val partsB = versionB.split(".")
        if (partsA.size < 2 || partsB.size < 2) return false
        return partsA[0] == partsB[0] && partsA[1] == partsB[1]
    }
}
