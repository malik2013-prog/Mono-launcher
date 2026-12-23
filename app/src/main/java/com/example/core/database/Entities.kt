package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "instances")
data class InstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mcVersion: String,
    val loaderType: String = "FABRIC",
    val loaderVersion: String = "0.16.9",
    val jreVersion: String = "JRE_21",
    val ramMb: Int = 3072,
    val gcType: String = "G1GC",
    val renderer: String = "GL4ES",
    val customJvmArgs: String = "-Dfml.ignoreInvalidMinecraftCertificates=true",
    val gameDirName: String,
    val isSelected: Boolean = false,
    val lastPlayedAt: Long = 0L,
    val playTimeMinutes: Int = 0,
    val isInstalled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val username: String,
    val uuid: String,
    val accountType: String,
    val authServerUrl: String = "",
    val skinVariant: String = "STEVE",
    val skinUrl: String = "",
    val capeUrl: String = "",
    val tokenKeyAlias: String = "",
    val isActive: Boolean = false,
    val expiresAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "installed_content")
data class InstalledContentEntity(
    @PrimaryKey val id: String,
    val instanceId: String,
    val projectId: String,
    val title: String,
    val author: String,
    val contentType: String,
    val versionNumber: String,
    val fileName: String,
    val sha1: String = "",
    val iconUrl: String = "",
    val isEnabled: Boolean = true,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "control_layouts")
data class ControlLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val buttonsJson: String,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "launcher_settings")
data class LauncherSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "DARK",
    val accentPalette: String = "JADE",
    val fontChoice: String = "SPACE_GROTESK",
    val backgroundPreset: String = "MONOLITH_NIGHT",
    val customBackgroundUri: String = "",
    val backgroundBlurDp: Float = 8f,
    val backgroundDimAlpha: Float = 0.72f,
    val defaultJre: String = "JRE_21",
    val defaultRenderer: String = "GL4ES",
    val defaultRamMb: Int = 3072,
    val defaultGc: String = "G1GC",
    val touchSensitivity: Float = 1.0f,
    val invertYAxis: Boolean = false,
    val deadZone: Float = 0.08f,
    val pointerCaptureEnabled: Boolean = true,
    val gamepadSupportEnabled: Boolean = true,
    val dynamicColorEnabled: Boolean = false,
    val showLogOnLaunch: Boolean = true,
    val maxConcurrentDownloads: Int = 6,
    val verifySha1: Boolean = true
)

@Entity(tableName = "api_cache")
data class ApiCacheEntity(
    @PrimaryKey val cacheKey: String,
    val provider: String,       // MODRINTH | CURSEFORGE
    val endpointType: String,   // SEARCH | PROJECT | VERSIONS
    val payloadJson: String,
    val sizeBytes: Int,
    val hitCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long
)

