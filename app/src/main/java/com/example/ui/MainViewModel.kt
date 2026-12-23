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
import com.example.core.network.CacheStats
import com.example.core.network.ContentProvider
import com.example.core.network.DependencyResolutionPlan
import com.example.core.network.DeviceCodeResponse
import com.example.core.network.DownloadProgress
import com.example.core.network.MojangVersionSummary
import com.example.core.network.UnifiedProject
import com.example.core.pojav.PojavCoreBridge
import com.example.core.pojav.PojavCoreStatus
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
    val versionFilter: String = "release",
    // Единый браузер Modrinth + CurseForge с кэшем и зависимостями
    val contentProvider: ContentProvider = ContentProvider.ALL,
    val contentResults: List<UnifiedProject> = emptyList(),
    val contentStatus: AsyncStatus = AsyncStatus.Idle,
    val contentQuery: String = "",
    val contentType: ContentType = ContentType.MOD,
    val contentServedFromCache: Boolean = false,
    val contentCacheAgeSec: Long = 0L,
    val contentWarnings: List<String> = emptyList(),
    val isCurseForgeKeyConfigured: Boolean = false,
    val resolvingProjectId: String? = null,
    val dependencyPlan: DependencyResolutionPlan? = null,
    val isInstallingPlan: Boolean = false,
    // Загрузка и запуск через ядро PojavLauncher
    val downloadProgress: DownloadProgress? = null,
    val isLaunching: Boolean = false,
    val pendingLaunchInstanceId: String? = null,
    val pojavCoreStatus: PojavCoreStatus? = null,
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

    val cacheStats: StateFlow<CacheStats> = repo.cacheStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CacheStats())

    private val _uiState = MutableStateFlow(
        LauncherUiState(isCurseForgeKeyConfigured = repo.contentRepo.isCurseForgeConfigured)
    )
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private var launchJob: Job? = null
    private var searchJob: Job? = null

    init {
        val coreStatus = PojavCoreBridge.inspectCore(app)
        _uiState.update { it.copy(pojavCoreStatus = coreStatus) }
        appendLog("[INIT] Monolith Launcher v2.0.0 (PojavLauncher Compose Shell)")
        appendLog("[ARCH] ABI: ${android.os.Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLog("[POJAV] ${coreStatus.summary}")
        appendLog(
            if (repo.contentRepo.isCurseForgeConfigured) {
                "[API] CurseForge API v1 подключён через Secrets/BuildConfig"
            } else {
                "[API] CurseForge API ключ не задан — активен Modrinth v2 (задайте CURSEFORGE_API_KEY в Secrets)"
            }
        )
        viewModelScope.launch {
            repo.ensureSeeded()
            val pruned = repo.pruneExpiredCache()
            if (pruned > 0) appendLog("[CACHE] Удалено $pruned устаревших записей из Room API-кэша")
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
        searchContent(query = "", forceRefresh = false)
    }

    fun appendLog(line: String) {
        val stamped = "[${timeFormat.format(Date())}] $line"
        _uiState.update { state ->
            state.copy(logLines = (state.logLines + stamped).takeLast(200))
        }
    }

    fun clearLogs() = _uiState.update { it.copy(logLines = emptyList()) }
    fun dismissStatusMessage() = _uiState.update { it.copy(statusMessage = null) }
    fun setLogConsoleVisible(visible: Boolean) = _uiState.update { it.copy(showLogConsole = visible) }

    fun consumePendingLaunch() = _uiState.update { it.copy(pendingLaunchInstanceId = null) }

    fun openGameActivityForTest() {
        val id = selectedInstance.value?.id ?: instances.value.firstOrNull()?.id ?: return
        _uiState.update { it.copy(pendingLaunchInstanceId = id) }
    }

    // ---- Mojang Manifest ----
    fun refreshMojangManifest() {
        viewModelScope.launch {
            _uiState.update { it.copy(versionsStatus = AsyncStatus.Loading) }
            repo.fetchMojangManifest().onSuccess { manifest ->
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
                _uiState.update { it.copy(versionsStatus = AsyncStatus.Error(msg)) }
            }
        }
    }

    fun setVersionFilter(type: String) = _uiState.update { it.copy(versionFilter = type) }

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
                gameDirName = "$safeDir-$mcVersion",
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
                repo.installVersion(summary, currentSettings.verifySha1) { appendLog(it) }
                    .collect { progress -> _uiState.update { it.copy(downloadProgress = progress) } }
            } else {
                appendLog("[WARN] Версия ${instance.mcVersion} не найдена в кэше манифеста — переход к профилю модлоадера и PojavLauncher")
            }

            val loaderType = runCatching { ModLoaderType.valueOf(instance.loaderType) }.getOrDefault(ModLoaderType.VANILLA)
            if (loaderType in setOf(ModLoaderType.FABRIC, ModLoaderType.QUILT, ModLoaderType.FORGE, ModLoaderType.NEOFORGE)) {
                repo.fetchModLoaderVersions(loaderType, instance.mcVersion).onSuccess { list ->
                    val chosen = list.firstOrNull { it.stable } ?: list.firstOrNull()
                    if (chosen != null && chosen.loaderVersion != instance.loaderVersion) {
                        repo.createOrUpdateInstance(instance.copy(loaderVersion = chosen.loaderVersion))
                        appendLog("[LOADER] Выбрана актуальная версия ${loaderType.displayName}: ${chosen.loaderVersion}")
                    }
                }.onFailure { err ->
                    appendLog("[LOADER] Не удалось обновить список ${loaderType.displayName}: ${err.message}")
                }
                repo.installModLoader(instance) { appendLog(it) }
                    .collect { progress -> _uiState.update { it.copy(downloadProgress = progress) } }
            }

            val rootDir = File(app.filesDir, "monolith").apply { mkdirs() }
            val spec = PojavCoreBridge.buildLaunchSpec(
                context = app,
                instance = instance,
                account = account,
                accessToken = account?.tokenKeyAlias?.takeIf { it.isNotBlank() }?.let { app.tokenVault.readToken(it) },
                mainClass = when (loaderType) {
                    ModLoaderType.FABRIC -> "net.fabricmc.loader.impl.launch.knot.KnotClient"
                    ModLoaderType.QUILT -> "org.quiltmc.loader.impl.launch.knot.KnotClient"
                    else -> "net.minecraft.client.main.Main"
                },
                rootDir = rootDir
            )
            appendLog("[POJAV] Аргументы подготовлены (${spec.jvmArgs.size} JVM flags, renderer=${rendererEnum.displayName})")

            repo.markInstanceInstalled(instance.id, true)
            _uiState.update {
                it.copy(
                    isLaunching = false,
                    pendingLaunchInstanceId = instance.id,
                    statusMessage = "Открытие GameActivity для ${instance.name}"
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

    // ---- Unified Modrinth + CurseForge Browser & Caching ----
    fun setContentProvider(provider: ContentProvider) {
        _uiState.update { it.copy(contentProvider = provider) }
        searchContent(_uiState.value.contentQuery, forceRefresh = false)
    }

    fun setContentType(type: ContentType) {
        _uiState.update { it.copy(contentType = type) }
        searchContent(_uiState.value.contentQuery, forceRefresh = false)
    }

    fun searchContent(query: String, forceRefresh: Boolean = false) {
        _uiState.update {
            it.copy(
                contentQuery = query,
                contentStatus = AsyncStatus.Loading,
                contentWarnings = emptyList()
            )
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val activeInst = selectedInstance.value
            val type = _uiState.value.contentType
            val loader = runCatching {
                ModLoaderType.valueOf(activeInst?.loaderType ?: "FABRIC")
            }.getOrNull()

            val result = repo.searchUnifiedContent(
                query = query.trim(),
                provider = _uiState.value.contentProvider,
                contentType = type,
                mcVersion = null,
                loader = if (type == ContentType.MOD) loader else null,
                forceRefresh = forceRefresh
            )
            result.onSuccess { batch ->
                appendLog(
                    "[SEARCH] ${_uiState.value.contentProvider.displayName}: найдено ${batch.items.size} " +
                        if (batch.servedFromCache) "(ИЗ КЭША, ${batch.cacheAgeSeconds}с)" else "(СВЕЖИЙ ЗАПРОС)"
                )
                _uiState.update {
                    it.copy(
                        contentResults = batch.items,
                        contentServedFromCache = batch.servedFromCache,
                        contentCacheAgeSec = batch.cacheAgeSeconds,
                        contentWarnings = batch.warnings,
                        contentStatus = AsyncStatus.Idle
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Ошибка загрузки каталога"
                appendLog("[ERROR] $msg")
                _uiState.update { it.copy(contentStatus = AsyncStatus.Error(msg)) }
            }
        }
    }

    fun clearApiCache() {
        viewModelScope.launch {
            repo.clearApiCache()
            appendLog("[CACHE] L1/L2 кэш Modrinth и CurseForge полностью очищен")
            _uiState.update { it.copy(statusMessage = "Кэш API очищен") }
        }
    }

    fun resolveAndPreviewDependencies(project: UnifiedProject) {
        val instance = selectedInstance.value ?: instances.value.firstOrNull() ?: return
        val loader = runCatching { ModLoaderType.valueOf(instance.loaderType) }.getOrDefault(ModLoaderType.FABRIC)
        val installedIds = allContent.value.filter { it.instanceId == instance.id }.map { it.projectId }.toSet()

        viewModelScope.launch {
            _uiState.update { it.copy(resolvingProjectId = project.id) }
            appendLog("[DEPS] Анализ зависимостей и совместимости для «${project.title}» (${instance.mcVersion} / ${loader.displayName})")
            val res = repo.resolveDependencies(
                project = project,
                targetMcVersion = instance.mcVersion,
                targetLoader = loader,
                installedProjectIds = installedIds
            )
            res.onSuccess { plan ->
                appendLog(
                    "[DEPS] Готово: обязательных=${plan.requiredItems.size}, опциональных=${plan.optionalItems.size}, " +
                        "конфликтов=${plan.incompatibleWarnings.size}, из кэша=${plan.resolvedFromCacheCount}"
                )
                _uiState.update { it.copy(dependencyPlan = plan, resolvingProjectId = null) }
            }.onFailure { err ->
                appendLog("[ERROR] Ошибка разрешения зависимостей: ${err.message}")
                _uiState.update {
                    it.copy(
                        resolvingProjectId = null,
                        statusMessage = "Ошибка зависимостей: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun dismissDependencyPlan() {
        _uiState.update { it.copy(dependencyPlan = null) }
    }

    fun confirmInstallDependencyPlan(plan: DependencyResolutionPlan, selectedOptionalIds: Set<String>) {
        val instance = selectedInstance.value ?: instances.value.firstOrNull() ?: return
        val contentType = _uiState.value.contentType
        val toInstall = buildList {
            add(plan.rootItem)
            addAll(plan.requiredItems)
            addAll(plan.optionalItems.filter { it.project.id in selectedOptionalIds })
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isInstallingPlan = true, dependencyPlan = null) }
            runCatching {
                repo.installResolvedBatch(
                    instance = instance,
                    items = toInstall,
                    folderName = contentType.folderName,
                    contentTypeName = contentType.name,
                    verifySha1 = settings.value.verifySha1
                ) { appendLog(it) }.collect { prog ->
                    _uiState.update { it.copy(downloadProgress = prog) }
                }
                repo.recordInstalledItems(instance.id, toInstall, contentType.name)
            }.onSuccess {
                val addedCount = toInstall.count { !it.alreadyInstalled }
                _uiState.update {
                    it.copy(
                        isInstallingPlan = false,
                        statusMessage = "Установлено файлов: $addedCount (включая зависимости)"
                    )
                }
            }.onFailure { err ->
                appendLog("[ERROR] Сбой пакетной установки: ${err.message}")
                _uiState.update {
                    it.copy(
                        isInstallingPlan = false,
                        statusMessage = "Ошибка установки: ${err.localizedMessage}"
                    )
                }
            }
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
            repo.authRepo.requestMicrosoftDeviceCode().onSuccess { code ->
                appendLog("[AUTH] Microsoft Device Code получен: ${code.userCode}")
                _uiState.update { it.copy(msDeviceCode = code, authBusy = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(authBusy = false, authError = err.localizedMessage ?: "Ошибка Microsoft OAuth")
                }
            }
        }
    }

    fun dismissDeviceCode() = _uiState.update { it.copy(msDeviceCode = null, authError = null) }

    fun signInElyBy(login: String, password: String, serverUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            repo.authRepo.authenticateElyBy(login, password, serverUrl).onSuccess { account ->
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

    fun updateSettings(transform: (LauncherSettingsEntity) -> LauncherSettingsEntity) {
        viewModelScope.launch(Dispatchers.IO) { repo.updateSettings(transform) }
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
