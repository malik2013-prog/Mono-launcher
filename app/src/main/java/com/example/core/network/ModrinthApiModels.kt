package com.example.core.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ModrinthSearchResponse(
    val hits: List<ModrinthProjectHit> = emptyList(),
    val offset: Int = 0,
    val limit: Int = 20,
    @Json(name = "total_hits") val totalHits: Int = 0
)

@JsonClass(generateAdapter = true)
data class ModrinthProjectHit(
    @Json(name = "project_id") val projectId: String,
    @Json(name = "project_type") val projectType: String,
    val slug: String,
    val author: String,
    val title: String,
    val description: String,
    val categories: List<String> = emptyList(),
    val downloads: Long = 0L,
    val follows: Long = 0L,
    @Json(name = "icon_url") val iconUrl: String? = null,
    @Json(name = "latest_version") val latestVersion: String? = null,
    @Json(name = "versions") val gameVersions: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ModrinthVersion(
    val id: String,
    @Json(name = "project_id") val projectId: String,
    val name: String,
    @Json(name = "version_number") val versionNumber: String,
    @Json(name = "game_versions") val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val files: List<ModrinthFile> = emptyList(),
    val dependencies: List<ModrinthDependency> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ModrinthFile(
    val hashes: ModrinthHashes,
    val url: String,
    val filename: String,
    val primary: Boolean = false,
    val size: Long = 0L
)

@JsonClass(generateAdapter = true)
data class ModrinthHashes(
    val sha1: String = "",
    val sha512: String = ""
)

@JsonClass(generateAdapter = true)
data class ModrinthDependency(
    @Json(name = "version_id") val versionId: String? = null,
    @Json(name = "project_id") val projectId: String? = null,
    @Json(name = "dependency_type") val dependencyType: String = "optional"
)

// Microsoft / Xbox Live / XSTS / Minecraft Profile models
@JsonClass(generateAdapter = true)
data class DeviceCodeResponse(
    @Json(name = "user_code") val userCode: String,
    @Json(name = "device_code") val deviceCode: String,
    @Json(name = "verification_uri") val verificationUri: String,
    @Json(name = "expires_in") val expiresIn: Int,
    val interval: Int = 5,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class OAuthTokenResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long = 3600L
)

@JsonClass(generateAdapter = true)
data class MinecraftProfileResponse(
    val id: String,
    val name: String,
    val skins: List<MinecraftSkinItem> = emptyList(),
    val capes: List<MinecraftCapeItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MinecraftSkinItem(
    val id: String,
    val state: String,
    val url: String,
    val variant: String = "CLASSIC"
)

@JsonClass(generateAdapter = true)
data class MinecraftCapeItem(
    val id: String,
    val state: String,
    val url: String,
    val alias: String = ""
)
