package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.database.InstalledContentEntity
import com.example.core.database.InstanceEntity
import com.example.core.model.ContentType
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import com.example.core.model.ModLoaderType
import com.example.core.network.ModrinthProjectHit
import com.example.core.network.MojangVersionSummary
import com.example.ui.AsyncStatus
import com.example.ui.LauncherUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun InstancesScreen(
    instances: List<InstanceEntity>,
    selectedInstance: InstanceEntity?,
    allContent: List<InstalledContentEntity>,
    uiState: LauncherUiState,
    onSelectInstance: (String) -> Unit,
    onCreateInstance: (String, String, ModLoaderType, JreRuntime, Int, GraphicsRenderer, GcAlgorithm) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onToggleContent: (InstalledContentEntity) -> Unit,
    onDeleteContent: (String) -> Unit,
    onRefreshManifest: () -> Unit,
    onChangeVersionFilter: (String) -> Unit,
    onInstallMojangVersion: (MojangVersionSummary) -> Unit,
    onChangeModrinthType: (ContentType) -> Unit,
    onSearchModrinth: (String) -> Unit,
    onInstallModrinth: (ModrinthProjectHit) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Сборки и контент",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Инстансы", "Mojang API", "Modrinth")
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

            when (activeTab) {
                0 -> InstancesTabContent(
                    instances = instances,
                    selectedInstance = selectedInstance,
                    allContent = allContent,
                    onSelectInstance = onSelectInstance,
                    onDeleteInstance = onDeleteInstance,
                    onToggleContent = onToggleContent,
                    onDeleteContent = onDeleteContent
                )
                1 -> MojangVersionsTabContent(
                    uiState = uiState,
                    onRefresh = onRefreshManifest,
                    onChangeFilter = onChangeVersionFilter,
                    onCreateFromVersion = onInstallMojangVersion
                )
                2 -> ModrinthBrowserTabContent(
                    activeInstance = selectedInstance,
                    uiState = uiState,
                    onChangeType = onChangeModrinthType,
                    onSearch = onSearchModrinth,
                    onInstall = onInstallModrinth
                )
            }
        }

        if (activeTab == 0) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("create_instance_fab"),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Создать сборку")
            }
        }
    }

    if (showCreateDialog) {
        CreateInstanceDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, ver, loader, jre, ram, renderer, gc ->
                onCreateInstance(name, ver, loader, jre, ram, renderer, gc)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun InstancesTabContent(
    instances: List<InstanceEntity>,
    selectedInstance: InstanceEntity?,
    allContent: List<InstalledContentEntity>,
    onSelectInstance: (String) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onToggleContent: (InstalledContentEntity) -> Unit,
    onDeleteContent: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(instances, key = { it.id }) { inst ->
            val isSelected = inst.id == selectedInstance?.id
            val instContent = allContent.filter { it.instanceId == inst.id }

            GlassCard(
                onClick = { onSelectInstance(inst.id) },
                borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = inst.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "instances/${inst.gameDirName}/",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            MonolithBadge(
                                text = "АКТИВНА",
                                color = StatusSuccess,
                                icon = Icons.Rounded.Check
                            )
                        }
                        if (instances.size > 1) {
                            IconButton(
                                onClick = { onDeleteInstance(inst.id) },
                                modifier = Modifier.testTag("delete_instance_${inst.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить сборку",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonolithBadge(text = inst.mcVersion, color = MaterialTheme.colorScheme.primary)
                        MonolithBadge(text = inst.loaderType, color = StatusWarning)
                        MonolithBadge(text = inst.jreVersion.replace("_", " "), color = StatusInfo)
                        MonolithBadge(text = inst.renderer, color = MaterialTheme.colorScheme.secondary)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "mods (${instContent.count { it.contentType == "MOD" }}) • shaderpacks (${instContent.count { it.contentType == "SHADER" }}) • resourcepacks (${instContent.count { it.contentType == "RESOURCEPACK" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isSelected && instContent.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        instContent.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.fileName} • v${item.versionNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = item.isEnabled,
                                    onCheckedChange = { onToggleContent(item) }
                                )
                                IconButton(onClick = { onDeleteContent(item.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Удалить файл",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MojangVersionsTabContent(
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = uiState.versionFilter == key,
                        onClick = { onChangeFilter(key) },
                        label = { Text(label) }
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("refresh_mojang_manifest")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить манифест Mojang")
            }
        }

        when (val status = uiState.versionsStatus) {
            AsyncStatus.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            is AsyncStatus.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ошибка Mojang API", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(4.dp))
                    Text(status.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            AsyncStatus.Idle -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { ver ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = ver.id,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    if (ver.id == uiState.latestRelease) {
                                        MonolithBadge(text = "LATEST", color = StatusSuccess)
                                    }
                                }
                                Text(
                                    text = "Релиз: ${ver.releaseTime.take(10)} • SHA-1: ${ver.sha1?.take(10) ?: "—"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onCreateFromVersion(ver) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Создать")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModrinthBrowserTabContent(
    activeInstance: InstanceEntity?,
    uiState: LauncherUiState,
    onChangeType: (ContentType) -> Unit,
    onSearch: (String) -> Unit,
    onInstall: (ModrinthProjectHit) -> Unit
) {
    var queryText by remember { mutableStateOf(uiState.modrinthQuery) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = queryText,
                onValueChange = { queryText = it },
                placeholder = { Text("Поиск на Modrinth (Sodium, Iris...)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("modrinth_search_input"),
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = { onSearch(queryText) },
                modifier = Modifier
                    .height(54.dp)
                    .testTag("modrinth_search_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Найти")
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ContentType.entries) { type ->
                FilterChip(
                    selected = uiState.modrinthType == type,
                    onClick = { onChangeType(type) },
                    label = { Text(type.displayName) }
                )
            }
        }

        activeInstance?.let {
            Text(
                text = "Установка в сборку: ${it.name} (${it.mcVersion} • ${it.loaderType})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        when (val status = uiState.modrinthStatus) {
            AsyncStatus.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            is AsyncStatus.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ошибка Modrinth API", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(status.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            AsyncStatus.Idle -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.modrinthResults, key = { it.projectId }) { hit ->
                    val isInstalling = uiState.installingProjectId == hit.projectId
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!hit.iconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = hit.iconUrl,
                                    contentDescription = hit.title,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(42.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = hit.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = hit.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "by ${hit.author} • ${formatDownloads(hit.downloads)} загрузок",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Button(
                                onClick = { onInstall(hit) },
                                enabled = !isInstalling,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                if (isInstalling) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Ставить")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateInstanceDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, ModLoaderType, JreRuntime, Int, GraphicsRenderer, GcAlgorithm) -> Unit
) {
    var name by remember { mutableStateOf("Новая сборка") }
    var mcVersion by remember { mutableStateOf("1.21.4") }
    var loader by remember { mutableStateOf(ModLoaderType.FABRIC) }
    var jre by remember { mutableStateOf(JreRuntime.JRE_21) }
    var renderer by remember { mutableStateOf(GraphicsRenderer.ZINK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Создать инстанс") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название сборки") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mcVersion,
                    onValueChange = { mcVersion = it },
                    label = { Text("Версия Minecraft") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Загрузчик модов:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ModLoaderType.entries) { item ->
                        FilterChip(
                            selected = loader == item,
                            onClick = { loader = item },
                            label = { Text(item.displayName) }
                        )
                    }
                }
                Text("Среда Java (JRE):", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(JreRuntime.entries) { item ->
                        FilterChip(
                            selected = jre == item,
                            onClick = { jre = item },
                            label = { Text("JRE ${item.majorVersion}") }
                        )
                    }
                }
                Text("Графический бэкенд:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GraphicsRenderer.entries) { item ->
                        FilterChip(
                            selected = renderer == item,
                            onClick = { renderer = item },
                            label = { Text(item.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(name, mcVersion, loader, jre, 4096, renderer, GcAlgorithm.G1GC)
                }
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun formatDownloads(count: Long): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fK".format(count / 1_000.0)
    else -> count.toString()
}
