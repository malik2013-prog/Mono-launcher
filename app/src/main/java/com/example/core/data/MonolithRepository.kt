package com.example.core.data

import com.example.core.controls.ControlLayoutSerializer
import com.example.core.controls.DefaultControlPresets
import com.example.core.database.AccountEntity
import com.example.core.database.ControlLayoutEntity
import com.example.core.database.InstalledContentEntity
import com.example.core.database.InstanceEntity
import com.example.core.database.LauncherSettingsEntity
import com.example.core.database.MonolithDatabase
import com.example.core.network.AuthRepository
import com.example.core.network.DownloadProgress
import com.example.core.network.ModrinthFile
import com.example.core.network.ModrinthProjectHit
import com.example.core.network.ModrinthVersion
import com.example.core.network.MojangDownloadRepository
import com.example.core.network.MojangVersionSummary
import com.example.core.network.VersionManifestV2
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

class MonolithRepository(
    private val db: MonolithDatabase,
    val mojangRepo: MojangDownloadRepository,
    val authRepo: AuthRepository
) {
    val instances: Flow<List<InstanceEntity>> = db.instanceDao().observeAll()
    val selectedInstance: Flow<InstanceEntity?> = db.instanceDao().observeSelected()
    val accounts: Flow<List<AccountEntity>> = db.accountDao().observeAll()
    val allContent: Flow<List<InstalledContentEntity>> = db.contentDao().observeAll()
    val controlLayouts: Flow<List<ControlLayoutEntity>> = db.controlLayoutDao().observeAll()
    val settings: Flow<LauncherSettingsEntity> = db.settingsDao().observe().map {
        it ?: LauncherSettingsEntity()
    }

    fun observeContentForInstance(instanceId: String): Flow<List<InstalledContentEntity>> =
        db.contentDao().observeForInstance(instanceId)

    suspend fun ensureSeeded() {
        if (db.settingsDao().get() == null) {
            db.settingsDao().upsert(LauncherSettingsEntity())
        }
        if (db.accountDao().count() == 0) {
            val defaultAccount = authRepo.createOfflineAccount("MonolithPilot", "STEVE")
            db.accountDao().upsert(defaultAccount)
        }
        if (db.instanceDao().count() == 0) {
            val defaultInstances = listOf(
                InstanceEntity(
                    id = "inst_fabric_1214",
                    name = "Vanilla+ Fabric 1.21.4",
                    mcVersion = "1.21.4",
                    loaderType = "FABRIC",
                    loaderVersion = "0.16.9",
                    jreVersion = "JRE_21",
                    ramMb = 4096,
                    gcType = "G1GC",
                    renderer = "ZINK",
                    gameDirName = "fabric-1.21.4",
                    isSelected = true,
                    playTimeMinutes = 142
                ),
                InstanceEntity(
                    id = "inst_forge_1201",
                    name = "Create & Tech 1.20.1",
                    mcVersion = "1.20.1",
                    loaderType = "FORGE",
                    loaderVersion = "47.3.0",
                    jreVersion = "JRE_17",
                    ramMb = 5120,
                    gcType = "ZGC",
                    renderer = "GL4ES",
                    gameDirName = "forge-1.20.1",
                    isSelected = false,
                    playTimeMinutes = 86
                ),
                InstanceEntity(
                    id = "inst_optifine_1122",
                    name = "Классика 1.12.2",
                    mcVersion = "1.12.2",
                    loaderType = "OPTIFINE",
                    loaderVersion = "HD_U_G5",
                    jreVersion = "JRE_8",
                    ramMb = 2048,
                    gcType = "SERIAL",
                    renderer = "GL4ES",
                    gameDirName = "classic-1.12.2",
                    isSelected = false,
                    playTimeMinutes = 54
                )
            )
            defaultInstances.forEach {
                mojangRepo.ensureInstanceDirectories(it.gameDirName)
                db.instanceDao().upsert(it)
            }
        }
        if (db.controlLayoutDao().count() == 0) {
            db.controlLayoutDao().upsert(
                ControlLayoutEntity(
                    id = "layout_default",
                    name = "Стандарт (WASD)",
                    description = "Классическая мобильная раскладка с радиальным меню слотов",
                    buttonsJson = ControlLayoutSerializer.toJson(DefaultControlPresets.standardPreset()),
                    isActive = true
                )
            )
            db.controlLayoutDao().upsert(
                ControlLayoutEntity(
                    id = "layout_pvp",
                    name = "PvP / Ультра",
                    description = "Добавлены F5, Q и макрос W+Ctrl для спринт-ударов",
                    buttonsJson = ControlLayoutSerializer.toJson(DefaultControlPresets.pvpPreset()),
                    isActive = false
                )
            )
        }
    }

    suspend fun selectInstance(id: String) = db.instanceDao().selectInstance(id)

    suspend fun createOrUpdateInstance(instance: InstanceEntity) {
        mojangRepo.ensureInstanceDirectories(instance.gameDirName)
        db.instanceDao().upsert(instance)
        if (instance.isSelected) {
            db.instanceDao().selectInstance(instance.id)
        }
    }

    suspend fun deleteInstance(id: String) {
        db.instanceDao().deleteById(id)
        val remaining = db.instanceDao().observeAll().first()
        if (remaining.isNotEmpty() && remaining.none { it.isSelected }) {
            db.instanceDao().selectInstance(remaining.first().id)
        }
    }

    suspend fun markInstanceInstalled(id: String, installed: Boolean) {
        val current = db.instanceDao().getById(id) ?: return
        db.instanceDao().update(current.copy(isInstalled = installed, lastPlayedAt = System.currentTimeMillis()))
    }

    suspend fun addOfflineAccount(username: String, skinVariant: String) {
        val account = authRepo.createOfflineAccount(username, skinVariant)
        db.accountDao().clearActive()
        db.accountDao().upsert(account)
    }

    suspend fun upsertActiveAccount(account: AccountEntity) {
        db.accountDao().clearActive()
        db.accountDao().upsert(account.copy(isActive = true))
    }

    suspend fun setActiveAccount(id: String) = db.accountDao().setActive(id)

    suspend fun deleteAccount(id: String) {
        db.accountDao().deleteById(id)
        val remaining = db.accountDao().observeAll().first()
        if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
            db.accountDao().setActive(remaining.first().id)
        }
    }

    suspend fun saveControlLayout(layout: ControlLayoutEntity) {
        db.controlLayoutDao().upsert(layout)
        if (layout.isActive) db.controlLayoutDao().setActive(layout.id)
    }

    suspend fun setActiveLayout(id: String) = db.controlLayoutDao().setActive(id)

    suspend fun deleteControlLayout(id: String) = db.controlLayoutDao().deleteById(id)

    suspend fun updateSettings(transform: (LauncherSettingsEntity) -> LauncherSettingsEntity) {
        val current = db.settingsDao().get() ?: LauncherSettingsEntity()
        db.settingsDao().upsert(transform(current))
    }

    suspend fun fetchMojangManifest(): Result<VersionManifestV2> = mojangRepo.fetchVersionManifest()

    fun installVersion(
        summary: MojangVersionSummary,
        verifySha1: Boolean,
        onLog: (String) -> Unit
    ): Flow<DownloadProgress> = mojangRepo.installMinecraftVersion(summary, verifySha1, onLog)

    suspend fun searchModrinth(
        query: String,
        projectType: String,
        mcVersion: String?,
        loaderSlug: String?
    ): Result<List<ModrinthProjectHit>> =
        mojangRepo.searchModrinth(query, projectType, mcVersion, loaderSlug)

    suspend fun fetchModrinthVersions(
        projectId: String,
        mcVersion: String?,
        loaderSlug: String?
    ): Result<List<ModrinthVersion>> =
        mojangRepo.getModrinthVersions(projectId, mcVersion, loaderSlug)

    suspend fun installModrinthItem(
        instance: InstanceEntity,
        hit: ModrinthProjectHit,
        version: ModrinthVersion,
        file: ModrinthFile,
        contentType: String,
        folderName: String,
        verifySha1: Boolean,
        onLog: (String) -> Unit
    ): Result<InstalledContentEntity> {
        val dlResult = mojangRepo.downloadModrinthFile(
            file = file,
            gameDirName = instance.gameDirName,
            folderName = folderName,
            verifySha1 = verifySha1,
            onLog = onLog
        )
        return dlResult.map {
            val entity = InstalledContentEntity(
                id = "${instance.id}_${hit.projectId}_${UUID.randomUUID().toString().take(6)}",
                instanceId = instance.id,
                projectId = hit.projectId,
                title = hit.title,
                author = hit.author,
                contentType = contentType,
                versionNumber = version.versionNumber,
                fileName = file.filename,
                sha1 = file.hashes.sha1,
                iconUrl = hit.iconUrl.orEmpty(),
                isEnabled = true
            )
            db.contentDao().upsert(entity)
            entity
        }
    }

    suspend fun toggleContentEnabled(id: String, enabled: Boolean) =
        db.contentDao().setEnabled(id, enabled)

    suspend fun deleteInstalledContent(id: String) = db.contentDao().deleteById(id)
}
