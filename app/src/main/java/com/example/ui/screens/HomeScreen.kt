package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.database.AccountEntity
import com.example.core.database.InstanceEntity
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import com.example.core.model.SkinVariant
import com.example.ui.LauncherUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkinPreview3D
import com.example.ui.components.StatusDot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun HomeScreen(
    instances: List<InstanceEntity>,
    selectedInstance: InstanceEntity?,
    activeAccount: AccountEntity?,
    uiState: LauncherUiState,
    installedModsCount: Int,
    onLaunchClick: () -> Unit,
    onSelectInstance: (String) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenLogs: () -> Unit,
    onNavigateToInstances: () -> Unit,
    onNavigateToControls: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = selectedInstance ?: instances.firstOrNull()
    val skinVariant = runCatching { SkinVariant.valueOf(activeAccount?.skinVariant ?: "STEVE") }
        .getOrDefault(SkinVariant.STEVE)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Верхняя панель бренда и аккаунта
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_monolith_icon),
                        contentDescription = "Логотип Monolith Launcher",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column {
                        Text(
                            text = "MONOLITH",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "JAVA EDITION LAUNCHER",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenLogs,
                        modifier = Modifier.testTag("home_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "Консоль логов JVM",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        onClick = onOpenAccounts,
                        modifier = Modifier.testTag("home_account_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "Профиль игрока",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = activeAccount?.username ?: "Войти",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Главная карточка с Hero-артом и интерактивным 3D-превью скина
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(238.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_monolith),
                        contentDescription = "Фон каньона Monolith",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE80B0D10),
                                        Color(0xB80B0D10),
                                        Color(0x550B0D10)
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xDF0B0D10)
                                    )
                                )
                            )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1.25f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusDot(color = StatusSuccess)
                                Text(
                                    text = if (activeAccount?.accountType == "MICROSOFT") "MICROSOFT OAUTH"
                                    else if (activeAccount?.accountType == "ELYBY") "ELY.BY AUTHLIB"
                                    else "ОФЛАЙН РЕЖИМ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusSuccess
                                )
                            }

                            Text(
                                text = active?.name ?: "Нет активной сборки",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MonolithBadge(
                                    text = active?.mcVersion ?: "—",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                MonolithBadge(
                                    text = active?.loaderType ?: "VANILLA",
                                    color = StatusWarning
                                )
                            }

                            Spacer(Modifier.height(2.dp))

                            Text(
                                text = "Моды: $installedModsCount • Наиграно: ${(active?.playTimeMinutes ?: 0) / 60} ч",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8C4D4)
                            )

                            Text(
                                text = "Потяните скин справа, чтобы вращать 3D",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF8C9AAD)
                            )
                        }

                        // Интерактивный 3D-превьювер персонажа
                        SkinPreview3D(
                            accentColor = MaterialTheme.colorScheme.primary,
                            skinVariant = skinVariant,
                            showCape = true,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(206.dp)
                                .testTag("skin_preview_3d")
                        )
                    }
                }
            }
        }

        // Кнопка ИГРАТЬ и прогресс-бар загрузки файлов Mojang
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onLaunchClick,
                    enabled = !uiState.isLaunching && active != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("launch_game_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (uiState.isLaunching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "ЗАПУСК И ПРОВЕРКА SHA-1...",
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ИГРАТЬ • ${active?.mcVersion ?: "MINECRAFT"}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                AnimatedVisibility(visible = uiState.downloadProgress != null) {
                    uiState.downloadProgress?.let { prog ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = prog.stage,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (prog.sha1Verified || prog.isCompleted) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = StatusSuccess,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = "${(prog.fraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { prog.fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = if (prog.errorMessage != null) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = prog.errorMessage ?: prog.currentFile,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (prog.errorMessage != null) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${prog.completedFiles}/${prog.totalFiles}",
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

        // Параметры среды выполнения активной сборки
        item {
            if (active != null) {
                val jre = runCatching { JreRuntime.valueOf(active.jreVersion) }.getOrDefault(JreRuntime.JRE_21)
                val renderer = runCatching { GraphicsRenderer.valueOf(active.renderer) }.getOrDefault(GraphicsRenderer.GL4ES)
                val gc = runCatching { GcAlgorithm.valueOf(active.gcType) }.getOrDefault(GcAlgorithm.G1GC)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryTile(
                        icon = Icons.Rounded.DeveloperBoard,
                        label = "JAVA",
                        value = "JRE ${jre.majorVersion}",
                        accent = StatusInfo,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        icon = Icons.Rounded.Memory,
                        label = "ОЗУ",
                        value = "${active.ramMb / 1024.0} ГБ".replace(".0 ", " "),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        icon = Icons.Rounded.Layers,
                        label = "РЕНДЕР",
                        value = renderer.displayName,
                        accent = StatusWarning,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        icon = Icons.Rounded.Speed,
                        label = "GC",
                        value = gc.displayName,
                        accent = Color(0xFFB388FF),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Карусель сборок (инстансов)
        item {
            SectionHeader(
                title = "Изолированные сборки",
                subtitle = "Отдельные папки mods, saves, shaderpacks и config",
                trailing = {
                    Surface(
                        onClick = onNavigateToInstances,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Все",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            )
        }

        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(instances, key = { it.id }) { inst ->
                    val isSelected = inst.id == active?.id
                    GlassCard(
                        onClick = { onSelectInstance(inst.id) },
                        borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        backgroundColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .width(214.dp)
                            .testTag("instance_card_${inst.id}")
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
                                MonolithBadge(
                                    text = inst.loaderType,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else StatusWarning
                                )
                                Text(
                                    text = inst.mcVersion,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = inst.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${inst.renderer} • ${inst.ramMb} МБ • ${inst.jreVersion.replace("_", " ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Быстрые инструменты лаунчера
        item {
            SectionHeader(title = "Инструменты")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    title = "Modrinth",
                    subtitle = "Моды и шейдеры",
                    icon = Icons.Rounded.Extension,
                    accent = StatusSuccess,
                    onClick = onNavigateToInstances,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Редактор HUD",
                    subtitle = "Кнопки и макросы",
                    icon = Icons.Rounded.Gamepad,
                    accent = StatusWarning,
                    onClick = onNavigateToControls,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Движок и тема",
                    subtitle = "JRE, Zink, фон",
                    icon = Icons.Rounded.Tune,
                    accent = StatusInfo,
                    onClick = onNavigateToSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.28f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        onClick = onClick,
        modifier = modifier,
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
