package com.example.core.network

import com.squareup.moshi.JsonClass

/**
 * Модели данных официального CurseForge Core API v1 (https://api.curseforge.com/v1/).
 * Game ID для Minecraft: Java Edition = 432.
 */
@JsonClass(generateAdapter = true)
data class CurseForgeSearchResponse(
    val data: List<CurseForgeMod> = emptyList(),
    val pagination: CurseForgePagination? = null
)

@JsonClass(generateAdapter = true)
data class CurseForgeModResponse(
    val data: CurseForgeMod
)

@JsonClass(generateAdapter = true)
data class CurseForgeBatchModsRequest(
    val modIds: List<Int>,
    val filterPcOnly: Boolean = true
)

@JsonClass(generateAdapter = true)
data class CurseForgeBatchModsResponse(
    val data: List<CurseForgeMod> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CurseForgePagination(
    val index: Int = 0,
    val pageSize: Int = 20,
    val resultCount: Int = 0,
    val totalCount: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CurseForgeMod(
    val id: Int,
    val gameId: Int = 432,
    val name: String,
    val slug: String,
    val summary: String = "",
    val downloadCount: Long = 0L,
    val classId: Int? = null,
    val authors: List<CurseForgeAuthor> = emptyList(),
    val logo: CurseForgeLogo? = null,
    val latestFiles: List<CurseForgeFile> = emptyList(),
    val latestFilesIndexes: List<CurseForgeFileIndex> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CurseForgeAuthor(
    val id: Int = 0,
    val name: String = "Unknown"
)

@JsonClass(generateAdapter = true)
data class CurseForgeLogo(
    val thumbnailUrl: String? = null,
    val url: String? = null
)

@JsonClass(generateAdapter = true)
data class CurseForgeFilesResponse(
    val data: List<CurseForgeFile> = emptyList(),
    val pagination: CurseForgePagination? = null
)

@JsonClass(generateAdapter = true)
data class CurseForgeFileResponse(
    val data: CurseForgeFile
)

@JsonClass(generateAdapter = true)
data class CurseForgeFile(
    val id: Int,
    val modId: Int = 0,
    val displayName: String = "",
    val fileName: String = "",
    val fileDate: String = "",
    val fileLength: Long = 0L,
    val downloadUrl: String? = null,
    val gameVersions: List<String> = emptyList(),
    val hashes: List<CurseForgeHash> = emptyList(),
    val dependencies: List<CurseForgeDependency> = emptyList()
) {
    val sha1Hash: String
        get() = hashes.firstOrNull { it.algo == 1 }?.value.orEmpty()
}

@JsonClass(generateAdapter = true)
data class CurseForgeHash(
    val value: String,
    val algo: Int // 1 = SHA-1, 2 = MD5
)

@JsonClass(generateAdapter = true)
data class CurseForgeDependency(
    val modId: Int,
    val relationType: Int // 1=Embedded, 2=Optional, 3=Required, 4=Tool, 5=Incompatible, 6=Include
)

@JsonClass(generateAdapter = true)
data class CurseForgeFileIndex(
    val gameVersion: String = "",
    val fileId: Int = 0,
    val filename: String = "",
    val modLoader: Int? = null
)

/**
 * Модели проекта Modrinth v2 для детальной загрузки зависимостей.
 */
@JsonClass(generateAdapter = true)
data class ModrinthProjectDetail(
    val id: String,
    val slug: String,
    val title: String,
    val description: String = "",
    val downloads: Long = 0L,
    val icon_url: String? = null,
    val project_type: String = "mod",
    val loaders: List<String> = emptyList(),
    val game_versions: List<String> = emptyList()
)

object CurseForgeConstants {
    const val MINECRAFT_GAME_ID = 432

    // Class IDs в CurseForge
    const val CLASS_MODS = 6
    const val CLASS_RESOURCE_PACKS = 12
    const val CLASS_MODPACKS = 4471
    const val CLASS_SHADERS = 6552

    // ModLoaderType enum в CurseForge API
    const val LOADER_ANY = 0
    const val LOADER_FORGE = 1
    const val LOADER_FABRIC = 4
    const val LOADER_QUILT = 5
    const val LOADER_NEOFORGE = 6

    fun classIdFor(projectType: String): Int = when (projectType) {
        "shader" -> CLASS_SHADERS
        "resourcepack" -> CLASS_RESOURCE_PACKS
        "modpack" -> CLASS_MODPACKS
        else -> CLASS_MODS
    }

    fun loaderIdFor(loaderSlug: String?): Int? = when (loaderSlug?.lowercase()) {
        "forge" -> LOADER_FORGE
        "fabric" -> LOADER_FABRIC
        "quilt" -> LOADER_QUILT
        "neoforge" -> LOADER_NEOFORGE
        else -> null
    }

    fun loaderSlugForId(id: Int?): String? = when (id) {
        LOADER_FORGE -> "forge"
        LOADER_FABRIC -> "fabric"
        LOADER_QUILT -> "quilt"
        LOADER_NEOFORGE -> "neoforge"
        else -> null
    }
}
