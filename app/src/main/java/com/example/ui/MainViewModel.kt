package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MonolithApplication
import com.example.core.controls.ControlButtonConfig
import com.example.core.controls.ControlLayoutSerializer
import com.example.core.controls.DefaultControlPresets
import com.example.core.database.AccountEntity
import com.example.core.database.ControlLayoutEntity
import com.example.core.database.InstalledContentEntity
import com.example.core.database.InstanceEntity
import com.example.core.database.LauncherSettingsEntity
import com.example.core.model.ContentType
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import com.example.core.model.ModLoaderType
import com.example.core.network.DeviceCodeResponse
import com.example.core.network.DownloadProgress
import com.example.core.network.ModrinthProjectHit
import com.example.core.network.MojangVersionSummary
import com.example.runtime.JRELauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface AsyncStatus {
    data object Idle : AsyncStatus
    data object Loading : AsyncStatus
    data class Error(val message: String) : AsyncStatus
}

data class LauncherUiState(
    val mojangVersions: List<MojangVersionSummary> = emptyList(),
    val latestRelease: String = "",
    val latestSnapshot: String = "",
    val versionsStatus: AsyncStatus = AsyncStatus.Idle,
    val versionFilter: String = "release", // release, snapshot, old_beta, old_alpha
    val modrinthResults: List<ModrinthProjectHit> = emptyList(),
    val modrinthStatus: AsyncStatus = AsyncStatus.Idle,
    val modrinthQuery: String = "",
    val modrinthType: ContentType = ContentType.MOD,
    val installingProjectId: String? = null,
    val downloadProgress: DownloadProgress? = null,
    val isLaunching: Boolean = false,
    val showPlayOverlay: Boolean = false,
    val showLogConsole: Boolean = false,
    val logLines: List<String> = emptyList(),
    val statusMessage: String? = null,
    val msDeviceCode: DeviceCodeResponse? = null,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val activeControlButtons: List<ControlButtonConfig> = DefaultControlPresets.standardPreset()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MonolithApplication
    private val repo = app.repository
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val instances: StateFlow<List<InstanceEntity>> = repo.instances
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedInstance: StateFlow<InstanceEntity?> = repo.selectedInstance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val accounts: StateFlow<List<AccountEntity>> = repo.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allContent: StateFlow<List<InstalledContentEntity>> = repo.allContent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val controlLayouts: StateFlow<List<ControlLayoutEntity>> = repo.controlLayouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<LauncherSettingsEntity> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LauncherSettingsEntity())

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private var launchJob: Job? = null
    private var modrinthJob: Job? = null

    init {
        appendLog("[INIT] Monolith Launcher v1.0.0 запущен")
        appendLog("[ARCH] ABI: ${android.os.Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLog(
            if (JRELauncher.isNativeBridgeLoaded()) {
                "[JNI] libmonolith_bridge.so загружена"
            } else {
                "[JNI] Режим предварительного просмотра (NDK-библиотека подключается при локальной сборке)"
            }
        )
        viewModelScope.launch {
            repo.ensureSeeded()
            repo.controlLayouts.collect { layouts ->
                val active = layouts.firstOrNull { it.isActive } ?: layouts.firstOrNull()
                if (active != null) {
                    val parsed = ControlLayoutSerializer.fromJson(active.buttonsJson)
                    if (parsed.isNotEmpty()) {
                        _uiState.update { it.copy(activeControlButtons = parsed) }
                    }
                }
            }
        }
        refreshMojangManifest()
        searchModrinth("")
    }

    fun appendLog(line: String) {
        val stamped = "[${timeFormat.format(Date())}] $line"
        _uiState.update { state ->
            val updated = (state.logLines + stamped).takeLast(180)
            state.copy(logLines = updated)
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logLines = emptyList()) }
    }

    fun dismissStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setLogConsoleVisible(visible: Boolean) {
        _uiState.update { it.copy(showLogConsole = visible) }
    }

    fun setPlayOverlayVisible(visible: Boolean) {
        _uiState.update { it.copy(showPlayOverlay = visible) }
    }

    // ---- Mojang Manifest ----
    fun refreshMojangManifest() {
        viewModelScope.launch {
            _uiState.update { it.copy(versionsStatus = AsyncStatus.Loading) }
            val result = repo.fetchMojangManifest()
            result.onSuccess { manifest ->
                appendLog("[MOJANG] Загружен манифест: ${manifest.versions.size} версий (Release: ${manifest.latest.release})")
                _uiState.update {
                    it.copy(
                        mojangVersions = manifest.versions,
                        latestRelease = manifest.latest.release,
                        latestSnapshot = manifest.latest.snapshot,
                        versionsStatus = AsyncStatus.Idle
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Нет связи с серверами Mojang"
                appendLog("[ERROR] $msg")
                _uiState.update {
                    it.copy(versionsStatus = AsyncStatus.Error(msg))
                }
            }
        }
    }

    fun setVersionFilter(type: String) {
        _uiState.update { it.copy(versionFilter = type) }
    }

    // ---- Instances ----
    fun selectInstance(id: String) {
        viewModelScope.launch {
            repo.selectInstance(id)
            val inst = instances.value.firstOrNull { it.id == id }
            if (inst != null) {
                appendLog("[PROFILE] Активная сборка: ${inst.name} (${inst.mcVersion} / ${inst.loaderType})")
            }
        }
    }

    fun createInstance(
        name: String,
        mcVersion: String,
        loader: ModLoaderType,
        jre: JreRuntime,
        ramMb: Int,
        renderer: GraphicsRenderer,
        gc: GcAlgorithm
    ) {
        viewModelScope.launch {
            val safeDir = name.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_-]"), "-")
                .trim('-')
                .ifBlank { "instance-${UUID.randomUUID().toString().take(6)}" }
            val instance = InstanceEntity(
                id = "inst_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifBlank { "Minecraft $mcVersion" },
                mcVersion = mcVersion,
                loaderType = loader.name,
                loaderVersion = defaultLoaderVersion(loader),
                jreVersion = jre.name,
                ramMb = ramMb,
                gcType = gc.name,
                renderer = renderer.name,
                gameDirName = "$safeDir-${mcVersion}",
                isSelected = true
            )
            repo.createOrUpdateInstance(instance)
            appendLog("[PROFILE] Создана сборка '${instance.name}' в instances/${instance.gameDirName}/")
            _uiState.update { it.copy(statusMessage = "Сборка «${instance.name}» создана") }
        }
    }

    fun updateInstanceRuntime(
        instance: InstanceEntity,
        jre: JreRuntime,
        renderer: GraphicsRenderer,
        ramMb: Int,
        gc: GcAlgorithm,
        customJvmArgs: String
    ) {
        viewModelScope.launch {
            repo.createOrUpdateInstance(
                instance.copy(
                    jreVersion = jre.name,
                    renderer = renderer.name,
                    ramMb = ramMb,
                    gcType = gc.name,
                    customJvmArgs = customJvmArgs
                )
            )
            _uiState.update { it.copy(statusMessage = "Параметры JVM обновлены для ${instance.name}") }
        }
    }

    fun deleteInstance(id: String) {
        viewModelScope.launch {
            repo.deleteInstance(id)
            _uiState.update { it.copy(statusMessage = "Сборка удалена") }
        }
    }

    // ---- Launch Flow ----
    fun launchActiveInstance() {
        val instance = selectedInstance.value ?: instances.value.firstOrNull() ?: return
        val account = accounts.value.firstOrNull { it.isActive } ?: accounts.value.firstOrNull()
        val currentSettings = settings.value

        launchJob?.cancel()
        launchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLaunching = true,
                    showLogConsole = currentSettings.showLogOnLaunch,
                    downloadProgress = DownloadProgress(
                        stage = "Подготовка среды ${instance.mcVersion}",
                        currentFile = "Проверка папок инстанса...",
                        completedFiles = 0,
                        totalFiles = 1,
                        downloadedBytes = 0L,
                        totalBytes = 0L
                    )
                )
            }
            val gameDir = repo.mojangRepo.ensureInstanceDirectories(instance.gameDirName)
            val jreEnum = runCatching { JreRuntime.valueOf(instance.jreVersion) }.getOrDefault(JreRuntime.JRE_21)
            val gcEnum = runCatching { GcAlgorithm.valueOf(instance.gcType) }.getOrDefault(GcAlgorithm.G1GC)
            val rendererEnum = runCatching { GraphicsRenderer.valueOf(instance.renderer) }.getOrDefault(GraphicsRenderer.GL4ES)

            appendLog("[LAUNCH] Старт «${instance.name}» | MC ${instance.mcVersion} | ${instance.loaderType}")
            appendLog("[LAUNCH] Runtime: ${jreEnum.label} | RAM: ${instance.ramMb} МБ | GC: ${gcEnum.displayName} | Renderer: ${rendererEnum.displayName}")

            val summary = _uiState.value.mojangVersions.firstOrNull { it.id == instance.mcVersion }
            if (summary != null) {
                repo.installVersion(summary, currentSettings.verifySha1) { line ->
                    appendLog(line)
                }.collect { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
            } else {
                appendLog("[WARN] Версия ${instance.mcVersion} не найдена в кэше манифеста — переход к конфигурации JVM")
            }

            // Собираем реальные аргументы JVM и Minecraft
            val jreDir = File(repo.mojangRepo.runtimesDir, jreEnum.dirName)
            val nativeLibDir = File(app.applicationInfo.nativeLibraryDir)
            val classPath = "${repo.mojangRepo.versionsDir}/${instance.mcVersion}/${instance.mcVersion}.jar"
            val jvmArgs = JRELauncher.buildJvmArgs(
                instance.ramMb,
                gcEnum.flag,
                instance.customJvmArgs,
                classPath,
                gameDir,
                if (account?.accountType == "ELYBY") "${gameDir.absolutePath}/authlib-injector.jar" else null,
                account?.authServerUrl
            )
            val gameArgs = listOf(
                "--username", account?.username ?: "MonolithPlayer",
                "--version", instance.mcVersion,
                "--gameDir", gameDir.absolutePath,
                "--assetsDir", repo.mojangRepo.assetsDir.absolutePath,
                "--assetIndex", instance.mcVersion,
                "--uuid", account?.uuid ?: "00000000-0000-0000-0000-000000000000",
                "--userType", if (account?.accountType == "MICROSOFT") "msa" else "legacy",
                "--versionType", "Monolith"
            )

            JRELauncher.launchSafely(
                jreDir,
                nativeLibDir,
                gameDir,
                rendererEnum.name,
                "net.minecraft.client.main.Main",
                jvmArgs,
                gameArgs
            ) { line -> appendLog(line) }

            repo.markInstanceInstalled(instance.id, true)
            _uiState.update {
                it.copy(
                    isLaunching = false,
                    showPlayOverlay = true,
                    statusMessage = "Оверлей игры открыт для ${instance.name}"
                )
            }
        }
    }

    fun installMojangVersionAsNewInstance(summary: MojangVersionSummary) {
        val recommendedJre = when {
            summary.id.startsWith("1.21") || summary.id.startsWith("1.20.5") || summary.id.startsWith("1.20.6") -> JreRuntime.JRE_21
            summary.id.startsWith("1.17") || summary.id.startsWith("1.18") || summary.id.startsWith("1.19") || summary.id.startsWith("1.20") -> JreRuntime.JRE_17
            else -> JreRuntime.JRE_8
        }
        createInstance(
            name = "Minecraft ${summary.id}",
            mcVersion = summary.id,
            loader = ModLoaderType.VANILLA,
            jre = recommendedJre,
            ramMb = settings.value.defaultRamMb,
            renderer = runCatching { GraphicsRenderer.valueOf(settings.value.defaultRenderer) }.getOrDefault(GraphicsRenderer.GL4ES),
            gc = runCatching { GcAlgorithm.valueOf(settings.value.defaultGc) }.getOrDefault(GcAlgorithm.G1GC)
        )
    }

    // ---- Modrinth Content Browser ----
    fun setModrinthContentType(type: ContentType) {
        _uiState.update { it.copy(modrinthType = type) }
        searchModrinth(_uiState.value.modrinthQuery)
    }

    fun searchModrinth(query: String) {
        _uiState.update { it.copy(modrinthQuery = query, modrinthStatus = AsyncStatus.Loading) }
        modrinthJob?.cancel()
        modrinthJob = viewModelScope.launch {
            val activeInst = selectedInstance.value
            val type = _uiState.value.modrinthType
            val loaderSlug = if (type == ContentType.MOD) {
                runCatching { ModLoaderType.valueOf(activeInst?.loaderType ?: "FABRIC").modrinthSlug }.getOrNull()
            } else null

            val result = repo.searchModrinth(
                query = query.trim(),
                projectType = type.projectType,
                mcVersion = null,
                loaderSlug = loaderSlug
            )
            result.onSuccess { hits ->
                _uiState.update {
                    it.copy(modrinthResults = hits, modrinthStatus = AsyncStatus.Idle)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(modrinthStatus = AsyncStatus.Error(err.localizedMessage ?: "Ошибка Modrinth API"))
                }
            }
        }
    }

    fun installModrinthProject(hit: ModrinthProjectHit) {
        val instance = selectedInstance.value ?: instances.value.firstOrNull() ?: return
        val contentType = _uiState.value.modrinthType
        viewModelScope.launch {
            _uiState.update { it.copy(installingProjectId = hit.projectId) }
            val loaderSlug = if (contentType == ContentType.MOD) {
                runCatching { ModLoaderType.valueOf(instance.loaderType).modrinthSlug }.getOrNull()
            } else null

            val versionsResult = repo.fetchModrinthVersions(
                projectId = hit.projectId,
                mcVersion = instance.mcVersion,
                loaderSlug = loaderSlug
            )
            versionsResult.onSuccess { versions ->
                val chosen = versions.firstOrNull()
                val file = chosen?.files?.firstOrNull { it.primary } ?: chosen?.files?.firstOrNull()
                if (chosen != null && file != null) {
                    val installRes = repo.installModrinthItem(
                        instance = instance,
                        hit = hit,
                        version = chosen,
                        file = file,
                        contentType = contentType.name,
                        folderName = contentType.folderName,
                        verifySha1 = settings.value.verifySha1
                    ) { appendLog(it) }
                    installRes.onSuccess {
                        _uiState.update { it.copy(statusMessage = "Установлено: ${hit.title} (${chosen.versionNumber})") }
                    }.onFailure { e ->
                        _uiState.update { it.copy(statusMessage = "Ошибка загрузки: ${e.localizedMessage}") }
                    }
                } else {
                    _uiState.update { it.copy(statusMessage = "Нет совместимых файлов для ${hit.title}") }
                }
            }.onFailure { e ->
                _uiState.update { it.copy(statusMessage = "Ошибка Modrinth: ${e.localizedMessage}") }
            }
            _uiState.update { it.copy(installingProjectId = null) }
        }
    }

    fun toggleInstalledContent(item: InstalledContentEntity) {
        viewModelScope.launch { repo.toggleContentEnabled(item.id, !item.isEnabled) }
    }

    fun deleteInstalledContent(id: String) {
        viewModelScope.launch { repo.deleteInstalledContent(id) }
    }

    // ---- Accounts ----
    fun addOfflineAccount(username: String, skinVariant: String) {
        viewModelScope.launch {
            repo.addOfflineAccount(username, skinVariant)
            appendLog("[AUTH] Создан офлайн-аккаунт: $username ($skinVariant)")
            _uiState.update { it.copy(statusMessage = "Офлайн-аккаунт «$username» активирован") }
        }
    }

    fun startMicrosoftDeviceCodeFlow() {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            val result = repo.authRepo.requestMicrosoftDeviceCode()
            result.onSuccess { code ->
                appendLog("[AUTH] Microsoft Device Code получен: ${code.userCode}")
                _uiState.update { it.copy(msDeviceCode = code, authBusy = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(authBusy = false, authError = err.localizedMessage ?: "Ошибка Microsoft OAuth")
                }
            }
        }
    }

    fun dismissDeviceCode() {
        _uiState.update { it.copy(msDeviceCode = null, authError = null) }
    }

    fun signInElyBy(login: String, password: String, serverUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            val result = repo.authRepo.authenticateElyBy(login, password, serverUrl)
            result.onSuccess { account ->
                repo.upsertActiveAccount(account)
                appendLog("[AUTH] Успешный вход Ely.by: ${account.username}")
                _uiState.update {
                    it.copy(authBusy = false, statusMessage = "Вход выполнен: ${account.username}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(authBusy = false, authError = err.localizedMessage ?: "Ошибка Ely.by")
                }
            }
        }
    }

    fun setActiveAccount(id: String) {
        viewModelScope.launch { repo.setActiveAccount(id) }
    }

    fun deleteAccount(id: String) {
        viewModelScope.launch { repo.deleteAccount(id) }
    }

    // ---- Custom Controls ----
    fun updateActiveControlButtons(buttons: List<ControlButtonConfig>) {
        _uiState.update { it.copy(activeControlButtons = buttons) }
    }

    fun saveControlLayout(name: String, buttons: List<ControlButtonConfig>) {
        viewModelScope.launch {
            val active = controlLayouts.value.firstOrNull { it.isActive }
            val entity = if (active != null && active.name == name) {
                active.copy(
                    buttonsJson = ControlLayoutSerializer.toJson(buttons),
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                ControlLayoutEntity(
                    id = "layout_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim().ifBlank { "Пользовательская" },
                    description = "${buttons.size} кнопок",
                    buttonsJson = ControlLayoutSerializer.toJson(buttons),
                    isActive = true,
                    updatedAt = System.currentTimeMillis()
                )
            }
            repo.saveControlLayout(entity)
            appendLog("[HUD] Раскладка «${entity.name}» сохранена (${buttons.size} кнопок)")
            _uiState.update { it.copy(statusMessage = "Раскладка «${entity.name}» сохранена") }
        }
    }

    fun applyLayoutPreset(layout: ControlLayoutEntity) {
        viewModelScope.launch {
            repo.setActiveLayout(layout.id)
            val buttons = ControlLayoutSerializer.fromJson(layout.buttonsJson)
            _uiState.update {
                it.copy(
                    activeControlButtons = buttons,
                    statusMessage = "Применена раскладка «${layout.name}»"
                )
            }
        }
    }

    fun exportActiveControlsJson(): String =
        ControlLayoutSerializer.toJson(_uiState.value.activeControlButtons)

    fun importControlsJson(json: String): Boolean {
        val parsed = ControlLayoutSerializer.fromJson(json)
        return if (parsed.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    activeControlButtons = parsed,
                    statusMessage = "Импортировано ${parsed.size} кнопок"
                )
            }
            saveControlLayout("Импорт ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}", parsed)
            true
        } else {
            _uiState.update { it.copy(statusMessage = "Неверный формат JSON раскладки") }
            false
        }
    }

    // ---- Settings ----
    fun updateSettings(transform: (LauncherSettingsEntity) -> LauncherSettingsEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateSettings(transform)
        }
    }

    fun importJreArchiveNotice(fileName: String) {
        appendLog("[JRE] Импорт архива среды выполнения: $fileName")
        _uiState.update { it.copy(statusMessage = "Архив $fileName добавлен в очередь распаковки JRE") }
    }

    private fun defaultLoaderVersion(loader: ModLoaderType): String = when (loader) {
        ModLoaderType.VANILLA -> ""
        ModLoaderType.FABRIC -> "0.16.9"
        ModLoaderType.FORGE -> "47.3.0"
        ModLoaderType.NEOFORGE -> "21.4.41-beta"
        ModLoaderType.QUILT -> "0.26.4"
        ModLoaderType.OPTIFINE -> "HD_U_J2"
    }
}
