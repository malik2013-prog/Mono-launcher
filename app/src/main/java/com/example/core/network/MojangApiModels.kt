package com.example.core.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VersionManifestV2(
    val latest: LatestVersions,
    val versions: List<MojangVersionSummary>
)

@JsonClass(generateAdapter = true)
data class LatestVersions(
    val release: String,
    val snapshot: String
)

@JsonClass(generateAdapter = true)
data class MojangVersionSummary(
    val id: String,
    val type: String, // release, snapshot, old_beta, old_alpha
    val url: String,
    val time: String,
    val releaseTime: String,
    val sha1: String? = null,
    val complianceLevel: Int = 0
)

@JsonClass(generateAdapter = true)
data class MojangVersionDetail(
    val id: String,
    val mainClass: String,
    val type: String,
    val assetIndex: AssetIndexRef,
    val downloads: VersionDownloads,
    val libraries: List<MojangLibrary> = emptyList(),
    val javaVersion: JavaVersionRequirement? = null
)

@JsonClass(generateAdapter = true)
data class AssetIndexRef(
    val id: String,
    val sha1: String,
    val size: Long,
    val totalSize: Long = 0L,
    val url: String
)

@JsonClass(generateAdapter = true)
data class VersionDownloads(
    val client: DownloadArtifact,
    val server: DownloadArtifact? = null
)

@JsonClass(generateAdapter = true)
data class DownloadArtifact(
    val path: String? = null,
    val sha1: String,
    val size: Long,
    val url: String
)

@JsonClass(generateAdapter = true)
data class MojangLibrary(
    val name: String,
    val downloads: LibraryDownloads? = null,
    val rules: List<LibraryRule>? = null
)

@JsonClass(generateAdapter = true)
data class LibraryDownloads(
    val artifact: DownloadArtifact? = null
)

@JsonClass(generateAdapter = true)
data class LibraryRule(
    val action: String,
    val os: OsRule? = null
)

@JsonClass(generateAdapter = true)
data class OsRule(
    val name: String? = null,
    val arch: String? = null
)

@JsonClass(generateAdapter = true)
data class JavaVersionRequirement(
    val component: String = "java-runtime-delta",
    val majorVersion: Int = 21
)

@JsonClass(generateAdapter = true)
data class AssetIndexManifest(
    val objects: Map<String, AssetObject> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class AssetObject(
    val hash: String,
    val size: Long
)

data class DownloadProgress(
    val stage: String,
    val currentFile: String,
    val completedFiles: Int,
    val totalFiles: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val sha1Verified: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = when {
            isCompleted -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalFiles > 0 -> (completedFiles.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}
