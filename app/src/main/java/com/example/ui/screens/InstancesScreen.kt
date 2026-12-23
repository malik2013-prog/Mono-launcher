package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.database.InstalledContentEntity
import com.example.core.database.InstanceEntity
import com.example.core.model.ContentType
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import com.example.core.model.ModLoaderType
import com.example.core.network.CacheStats
import com.example.core.network.CompatibilityLevel
import com.example.core.network.ContentProvider
import com.example.core.network.DependencyResolutionPlan
import com.example.core.network.ModLoaderCompatibilityChecker
import com.example.core.network.MojangVersionSummary
import com.example.core.network.UnifiedProject
import com.example.ui.AsyncStatus
import com.example.ui.LauncherUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun InstancesScreen(
    instances: List<InstanceEntity>,
    selectedInstance: InstanceEntity?,
    allContent: List<InstalledContentEntity>,
    cacheStats: CacheStats,
    uiState: LauncherUiState,
    onSelectInstance: (String) -> Unit,
    onCreateInstance: (String, String, ModLoaderType, JreRuntime, Int, GraphicsRenderer, GcAlgorithm) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onToggleContent: (InstalledContentEntity) -> Unit,
    onDeleteContent: (String) -> Unit,
    onRefreshManifest: () -> Unit,
    onChangeVersionFilter: (String) -> Unit,
    onInstallMojangVersion: (MojangVersionSummary) -> Unit,
    onChangeProvider: (ContentProvider) -> Unit,
    onChangeContentType: (ContentType) -> Unit,
    onSearchContent: (String, Boolean) -> Unit,
    onClearCache: () -> Unit,
    onResolveDependencies: (UnifiedProject) -> Unit,
    onConfirmInstallPlan: (DependencyResolutionPlan, Set<String>) -> Unit,
    onDismissDependencyPlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Сборки и контент",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    val tabs = listOf("Инстансы", "Mojang API", "Каталог")
                    tabs.forEachIndexed { index, title ->
                        SegmentedButton(
                            selected = activeTab == index,
                            onClick = { activeTab = index },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            modifier = Modifier.testTag("instances_tab_$index")
                        ) {
                            Text(title, maxLines = 1)
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> InstancesHorizontalSplitTab(
                    instances = instances,
                    selectedInstance = selectedInstance,
                    allContent = allContent,
                    onSelectInstance = onSelectInstance,
                    onDeleteInstance = onDeleteInstance,
                    onToggleContent = onToggleContent,
                    onDeleteContent = onDeleteContent,
                    onOpenCreate = { showCreateDialog = true }
                )
                1 -> MojangVersionsGridTab(
                    uiState = uiState,
                    onRefresh = onRefreshManifest,
                    onChangeFilter = onChangeVersionFilter,
                    onCreateFromVersion = onInstallMojangVersion
                )
                2 -> UnifiedContentGridTab(
                    activeInstance = selectedInstance,
                    cacheStats = cacheStats,
                    uiState = uiState,
                    onChangeProvider = onChangeProvider,
                    onChangeType = onChangeContentType,
                    onSearch = onSearchContent,
                    onClearCache = onClearCache,
                    onResolve = onResolveDependencies
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateInstanceHorizontalDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, ver, loader, jre, ram, renderer, gc ->
                onCreateInstance(name, ver, loader, jre, ram, renderer, gc)
                showCreateDialog = false
            }
        )
    }

    uiState.dependencyPlan?.let { plan ->
        DependencyPlanHorizontalDialog(
            plan = plan,
            onConfirm = { optionalIds -> onConfirmInstallPlan(plan, optionalIds) },
            onDismiss = onDismissDependencyPlan
        )
    }
}

/**
 * Горизонтальный List-Detail для изолированных сборок:
 * слева список профилей, справа детали и установленные моды/шейдеры/ресурспаки.
 */
@Composable
private fun InstancesHorizontalSplitTab(
    instances: List<InstanceEntity>,
    selectedInstance: InstanceEntity?,
    allContent: List<InstalledContentEntity>,
    onSelectInstance: (String) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onToggleContent: (InstalledContentEntity) -> Unit,
    onDeleteContent: (String) -> Unit,
    onOpenCreate: () -> Unit
) {
    val active = selectedInstance ?: instances.firstOrNull()
    val activeContent = remember(allContent, active?.id) {
        allContent.filter { it.instanceId == active?.id }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Левая панель: список инстансов + кнопка создания
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(instances, key = { it.id }) { inst ->
                    val isSelected = inst.id == active?.id
                    val count = allContent.count { it.instanceId == inst.id }
                    GlassCard(
                        onClick = { onSelectInstance(inst.id) },
                        borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        backgroundColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = inst.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonolithBadge(inst.mcVersion, MaterialTheme.colorScheme.primary)
                                    MonolithBadge(inst.loaderType, StatusWarning)
                                    MonolithBadge("$count шт.", StatusInfo)
                                }
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Выбрана", tint = StatusSuccess, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Button(
                onClick = onOpenCreate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_instance_fab"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Новая сборка")
            }
        }

        // Правая панель: конфигурация активной сборки и установленные файлы
        GlassCard(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight()
        ) {
            if (active == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Выберите сборку слева", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(active.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                            Text("instances/${active.gameDirName}/", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (instances.size > 1) {
                            IconButton(
                                onClick = { onDeleteInstance(active.id) },
                                modifier = Modifier.testTag("delete_instance_${active.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить сборку", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonolithBadge(active.jreVersion.replace("_", " "), StatusInfo)
                        MonolithBadge(active.renderer, StatusWarning)
                        MonolithBadge("${active.ramMb} МБ", MaterialTheme.colorScheme.primary)
                        MonolithBadge(active.gcType, StatusSuccess)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "mods (${activeContent.count { it.contentType == "MOD" }}) • shaderpacks (${activeContent.count { it.contentType == "SHADER" }}) • resourcepacks (${activeContent.count { it.contentType == "RESOURCEPACK" }})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (activeContent.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                "Файлы не установлены — перейдите во вкладку «Каталог»",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(activeContent, key = { it.id }) { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${item.fileName} • v${item.versionNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(checked = item.isEnabled, onCheckedChange = { onToggleContent(item) })
                                    IconButton(onClick = { onDeleteContent(item.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить файл", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Горизонтальная 3-колоночная сетка версий Mojang API.
 */
@Composable
private fun MojangVersionsGridTab(
    uiState: LauncherUiState,
    onRefresh: () -> Unit,
    onChangeFilter: (String) -> Unit,
    onCreateFromVersion: (MojangVersionSummary) -> Unit
) {
    val filters = listOf(
        "release" to "Релизы",
        "snapshot" to "Снапшоты",
        "old_beta" to "Old Beta",
        "old_alpha" to "Old Alpha"
    )
    val filtered = remember(uiState.mojangVersions, uiState.versionFilter) {
        uiState.mojangVersions.filter { it.type == uiState.versionFilter }.take(60)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(filters) { (key, label) ->
                    FilterChip(selected = uiState.versionFilter == key, onClick = { onChangeFilter(key) }, label = { Text(label) })
                }
            }
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_mojang_manifest")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить манифест Mojang")
            }
        }

        when (val status = uiState.versionsStatus) {
            AsyncStatus.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is AsyncStatus.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ошибка Mojang API", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(status.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            AsyncStatus.Idle -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 200.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { ver ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ver.id, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    if (ver.id == uiState.latestRelease) MonolithBadge("NEW", StatusSuccess)
                                }
                                Text(ver.releaseTime.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onCreateFromVersion(ver) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Создать ${ver.id}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Горизонтальная 2-колоночная сетка каталога Modrinth и CurseForge.
 */
@Composable
private fun UnifiedContentGridTab(
    activeInstance: InstanceEntity?,
    cacheStats: CacheStats,
    uiState: LauncherUiState,
    onChangeProvider: (ContentProvider) -> Unit,
    onChangeType: (ContentType) -> Unit,
    onSearch: (String, Boolean) -> Unit,
    onClearCache: () -> Unit,
    onResolve: (UnifiedProject) -> Unit
) {
    var queryText by remember { mutableStateOf(uiState.contentQuery) }
    val targetLoader = remember(activeInstance?.loaderType) {
        runCatching { ModLoaderType.valueOf(activeInstance?.loaderType ?: "FABRIC") }.getOrDefault(ModLoaderType.FABRIC)
    }
    val targetMcVersion = activeInstance?.mcVersion ?: "1.21.4"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Компактная строка: поиск + провайдер + кэш
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = queryText,
                onValueChange = { queryText = it },
                placeholder = { Text("Поиск (Sodium, Create...)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                modifier = Modifier.weight(1f).testTag("content_search_input"),
                shape = RoundedCornerShape(12.dp)
            )
            Button(
                onClick = { onSearch(queryText, false) },
                modifier = Modifier.height(52.dp).testTag("content_search_button"),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Найти") }

            GlassCard(borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        Icons.Rounded.Cached,
                        contentDescription = null,
                        tint = if (uiState.contentServedFromCache) StatusSuccess else StatusInfo,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("${cacheStats.totalEntries}/${cacheStats.totalHits}", style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { onSearch(queryText, true) }, modifier = Modifier.testTag("force_refresh_content")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить без кэша", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onClearCache, modifier = Modifier.testTag("clear_api_cache")) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Очистить кэш", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ContentProvider.entries) { provider ->
                FilterChip(selected = uiState.contentProvider == provider, onClick = { onChangeProvider(provider) }, label = { Text(provider.displayName) })
            }
            items(ContentType.entries) { type ->
                FilterChip(selected = uiState.contentType == type, onClick = { onChangeType(type) }, label = { Text(type.displayName) })
            }
        }

        uiState.contentWarnings.forEach { warn ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(14.dp))
                Text(warn, style = MaterialTheme.typography.labelSmall, color = StatusWarning, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        when (val status = uiState.contentStatus) {
            AsyncStatus.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is AsyncStatus.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Ошибка API", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(status.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            AsyncStatus.Idle -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.contentResults, key = { "${it.provider}:${it.id}" }) { project ->
                    val isResolving = uiState.resolvingProjectId == project.id
                    val compat = remember(project.id, targetMcVersion, targetLoader) {
                        ModLoaderCompatibilityChecker.checkProject(project, targetMcVersion, targetLoader)
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!project.iconUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = project.iconUrl,
                                        contentDescription = project.title,
                                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MonolithBadge(
                                            project.providerEnum.badge,
                                            if (project.providerEnum == ContentProvider.MODRINTH) StatusSuccess else StatusWarning
                                        )
                                        Text(
                                            project.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        project.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onResolve(project) },
                                    enabled = !isResolving,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("resolve_deps_${project.id}")
                                ) {
                                    if (isResolving) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    else Text("Ставить", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MonolithBadge(compat.level.label, compatibilityColor(compat.level))
                                Text(
                                    "${formatDownloads(project.downloads)}" + if (project.fromCache) " • КЭШ" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DependencyPlanHorizontalDialog(
    plan: DependencyResolutionPlan,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedOptional = remember(plan) { mutableStateListOf<String>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("План установки и зависимости", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Левая колонка: основной мод и конфликты
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassCard(
                            borderColor = compatibilityColor(plan.rootItem.compatibility.level).copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(plan.rootItem.project.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(plan.rootItem.version.fileName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MonolithBadge(plan.rootItem.compatibility.reason, compatibilityColor(plan.rootItem.compatibility.level))
                            }
                        }
                        plan.incompatibleWarnings.forEach { warning ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp))
                                Text(warning, style = MaterialTheme.typography.bodySmall, color = StatusError)
                            }
                        }
                        Text(
                            "Объём: ${formatSizeBytes(plan.totalRequiredBytes)} • Из кэша: ${plan.resolvedFromCacheCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Правая колонка: обязательные и опциональные зависимости
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (plan.requiredItems.isNotEmpty()) {
                            Text("Обязательные (${plan.requiredItems.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            plan.requiredItems.forEach { item ->
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.project.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(item.compatibility.reason, style = MaterialTheme.typography.labelSmall, color = compatibilityColor(item.compatibility.level))
                                    }
                                    if (item.alreadyInstalled) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                    else Text(formatSizeBytes(item.version.fileSize), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (plan.optionalItems.isNotEmpty()) {
                            Text("Опциональные (${plan.optionalItems.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            plan.optionalItems.forEach { item ->
                                val checked = item.project.id in selectedOptional
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { if (it) selectedOptional.add(item.project.id) else selectedOptional.remove(item.project.id) }
                                    )
                                    Text("${item.project.title} (${formatSizeBytes(item.version.fileSize)})", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (plan.requiredItems.isEmpty() && plan.optionalItems.isEmpty()) {
                            Text("Дополнительные зависимости не требуются", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(selectedOptional.toSet()) },
                        modifier = Modifier.testTag("confirm_install_plan")
                    ) {
                        val count = (listOf(plan.rootItem) + plan.requiredItems).count { !it.alreadyInstalled } + selectedOptional.size
                        Text(if (plan.hasBlockingConflict) "Всё равно ставить ($count)" else "Установить ($count)")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateInstanceHorizontalDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, ModLoaderType, JreRuntime, Int, GraphicsRenderer, GcAlgorithm) -> Unit
) {
    var name by remember { mutableStateOf("Новая сборка") }
    var mcVersion by remember { mutableStateOf("1.21.4") }
    var loader by remember { mutableStateOf(ModLoaderType.FABRIC) }
    var jre by remember { mutableStateOf(JreRuntime.JRE_21) }
    var renderer by remember { mutableStateOf(GraphicsRenderer.ZINK) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Создать изолированную сборку", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = mcVersion, onValueChange = { mcVersion = it }, label = { Text("Версия Minecraft") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Column(modifier = Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Загрузчик:", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ModLoaderType.entries) { item ->
                                FilterChip(selected = loader == item, onClick = { loader = item }, label = { Text(item.displayName) })
                            }
                        }
                        Text("JRE и рендер:", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(JreRuntime.entries) { item ->
                                FilterChip(selected = jre == item, onClick = { jre = item }, label = { Text("JRE ${item.majorVersion}") })
                            }
                            items(GraphicsRenderer.entries) { item ->
                                FilterChip(selected = renderer == item, onClick = { renderer = item }, label = { Text(item.displayName) })
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onCreate(name, mcVersion, loader, jre, 4096, renderer, GcAlgorithm.G1GC) }) { Text("Создать") }
                }
            }
        }
    }
}

@Composable
private fun compatibilityColor(level: CompatibilityLevel): Color = when (level) {
    CompatibilityLevel.COMPATIBLE -> StatusSuccess
    CompatibilityLevel.BRIDGE_COMPATIBLE -> StatusInfo
    CompatibilityLevel.VERSION_PARTIAL -> StatusWarning
    CompatibilityLevel.LOADER_MISMATCH, CompatibilityLevel.VERSION_MISMATCH -> StatusError
    CompatibilityLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun formatDownloads(count: Long): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fK".format(count / 1_000.0)
    else -> count.toString()
}

private fun formatSizeBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f МБ".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.0f КБ".format(bytes / 1024.0)
    else -> "$bytes Б"
}
