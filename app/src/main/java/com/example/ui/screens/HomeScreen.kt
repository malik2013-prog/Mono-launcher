package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

    val jre = runCatching { JreRuntime.valueOf(active?.jreVersion ?: "JRE_21") }.getOrDefault(JreRuntime.JRE_21)
    val renderer = runCatching { GraphicsRenderer.valueOf(active?.renderer ?: "GL4ES") }.getOrDefault(GraphicsRenderer.GL4ES)
    val gc = runCatching { GcAlgorithm.valueOf(active?.gcType ?: "G1GC") }.getOrDefault(GcAlgorithm.G1GC)

    // Горизонтальная двухколоночная компоновка лаунчера
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Левая колонка: бренд, hero-карточка активной сборки, телеметрия, карусель инстансов, кнопка ИГРАТЬ
        Column(
            modifier = Modifier
                .weight(1.38f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Заголовок и быстрые кнопки
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "MONOLITH LAUNCHER",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Minecraft: Java Edition • OpenJDK + LWJGL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuickChipAction("Каталог", Icons.Rounded.Extension, onNavigateToInstances)
                    QuickChipAction("HUD", Icons.Rounded.Gamepad, onNavigateToControls)
                    QuickChipAction("Движок", Icons.Rounded.Tune, onNavigateToSettings)
                    IconButton(onClick = onOpenLogs, modifier = Modifier.testTag("home_logs_button")) {
                        Icon(
                            Icons.Rounded.Terminal,
                            contentDescription = "Логи JVM",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Hero-карточка активной сборки
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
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
                                    colors = listOf(Color(0xEB0B0D10), Color(0xBA0B0D10), Color(0x660B0D10))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusDot(color = StatusSuccess)
                                Text(
                                    text = when (activeAccount?.accountType) {
                                        "MICROSOFT" -> "MICROSOFT OAUTH"
                                        "ELYBY" -> "ELY.BY AUTHLIB"
                                        else -> "ОФЛАЙН РЕЖИМ"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusSuccess
                                )
                                Spacer(Modifier.width(4.dp))
                                MonolithBadge(text = active?.mcVersion ?: "—", color = MaterialTheme.colorScheme.primary)
                                MonolithBadge(text = active?.loaderType ?: "VANILLA", color = StatusWarning)
                            }
                            Text(
                                text = active?.name ?: "Нет активной сборки",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Моды: $installedModsCount • Папка: instances/${active?.gameDirName ?: "default"}/ • Наиграно: ${(active?.playTimeMinutes ?: 0) / 60} ч",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC2CDDC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Телеметрия JVM
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TelemetryPill(Icons.Rounded.DeveloperBoard, "JRE ${jre.majorVersion}", StatusInfo, Modifier.weight(1f))
                            TelemetryPill(Icons.Rounded.Memory, "${(active?.ramMb ?: 4096) / 1024} ГБ", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            TelemetryPill(Icons.Rounded.Layers, renderer.displayName, StatusWarning, Modifier.weight(1f))
                            TelemetryPill(Icons.Rounded.Speed, gc.displayName, Color(0xFFB388FF), Modifier.weight(1f))
                        }
                    }
                }
            }

            // Горизонтальная лента сборок
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(instances, key = { it.id }) { inst ->
                    val isSelected = inst.id == active?.id
                    GlassCard(
                        onClick = { onSelectInstance(inst.id) },
                        borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        backgroundColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .width(184.dp)
                            .testTag("instance_card_${inst.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = inst.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = inst.mcVersion,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "${inst.loaderType} • ${inst.renderer} • ${inst.ramMb}M",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Прогресс-бар загрузки + кнопка ИГРАТЬ
            AnimatedVisibility(visible = uiState.downloadProgress != null) {
                uiState.downloadProgress?.let { prog ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(prog.stage, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    Text(
                                        "${(prog.fraction * 100).toInt()}% • ${prog.completedFiles}/${prog.totalFiles}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { prog.fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                )
                            }
                            if (prog.sha1Verified || prog.isCompleted) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Правая колонка: 3D-превьювер скина + карточка аккаунта + главная кнопка ИГРАТЬ
        GlassCard(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight(),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    onClick = onOpenAccounts,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_account_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Аккаунт",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAccount?.username ?: "Войти",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeAccount?.accountType ?: "Офлайн",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    SkinPreview3D(
                        accentColor = MaterialTheme.colorScheme.primary,
                        skinVariant = skinVariant,
                        showCape = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("skin_preview_3d")
                    )
                    Text(
                        text = "3D • потяните для вращения",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                    )
                }

                Button(
                    onClick = onLaunchClick,
                    enabled = !uiState.isLaunching && active != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("launch_game_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (uiState.isLaunching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("ЗАПУСК...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "ИГРАТЬ",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    icon: ImageVector,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xAA0B0D10))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickChipAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
