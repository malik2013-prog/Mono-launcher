package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.InstanceEntity
import com.example.core.database.LauncherSettingsEntity
import com.example.core.model.AccentPalette
import com.example.core.model.BackgroundPreset
import com.example.core.model.FontChoice
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import com.example.core.model.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning

@Composable
fun SettingsScreen(
    settings: LauncherSettingsEntity,
    selectedInstance: InstanceEntity?,
    onUpdateSettings: ((LauncherSettingsEntity) -> LauncherSettingsEntity) -> Unit,
    onUpdateInstanceRuntime: (InstanceEntity, JreRuntime, GraphicsRenderer, Int, GcAlgorithm, String) -> Unit,
    onImportJreArchive: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeJre = runCatching { JreRuntime.valueOf(selectedInstance?.jreVersion ?: settings.defaultJre) }
        .getOrDefault(JreRuntime.JRE_21)
    val activeRenderer = runCatching { GraphicsRenderer.valueOf(selectedInstance?.renderer ?: settings.defaultRenderer) }
        .getOrDefault(GraphicsRenderer.GL4ES)
    val activeGc = runCatching { GcAlgorithm.valueOf(selectedInstance?.gcType ?: settings.defaultGc) }
        .getOrDefault(GcAlgorithm.G1GC)
    val activeRam = selectedInstance?.ramMb ?: settings.defaultRamMb

    var jvmFlags by remember(selectedInstance?.id, selectedInstance?.customJvmArgs) {
        mutableStateOf(selectedInstance?.customJvmArgs ?: "-Dfml.ignoreInvalidMinecraftCertificates=true")
    }

    // Zero-permission Photo Picker для кастомного фона
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateSettings {
                it.copy(
                    backgroundPreset = BackgroundPreset.CUSTOM.name,
                    customBackgroundUri = uri.toString()
                )
            }
        }
    }

    // SAF-выбор для импорта .tar.xz архива JRE
    val jrePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportJreArchive(uri.lastPathSegment ?: "custom-jre.tar.xz")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Движок и кастомизация",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (selectedInstance != null) "Профиль: ${selectedInstance.name}"
                    else "Глобальные параметры JVM и темы",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // ---- 1. Менеджер Java (JRE 8 / 17 / 21) ----
        item {
            SectionHeader(
                title = "Среда Java (OpenJDK)",
                subtitle = "Переключение JRE и импорт .tar.xz для ARM64/x86_64",
                trailing = {
                    OutlinedButton(
                        onClick = { jrePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("import_jre_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".tar.xz")
                    }
                }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JreRuntime.entries.forEach { jre ->
                    val selected = activeJre == jre
                    GlassCard(
                        onClick = {
                            onUpdateSettings { it.copy(defaultJre = jre.name) }
                            selectedInstance?.let {
                                onUpdateInstanceRuntime(it, jre, activeRenderer, activeRam, activeGc, jvmFlags)
                            }
                        },
                        borderColor = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeveloperBoard,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else StatusInfo
                                )
                                Column {
                                    Text(jre.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(jre.recommendedFor, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (selected) {
                                MonolithBadge(text = "ВЫБРАНО", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        // ---- 2. Память ОЗУ и Сборщик мусора ----
        item {
            SectionHeader(title = "Память JVM и сборщик мусора")
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Выделено ОЗУ (-Xmx)", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "$activeRam МБ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = activeRam.toFloat(),
                        onValueChange = { newVal ->
                            val snapped = (newVal / 256f).toInt() * 256
                            onUpdateSettings { it.copy(defaultRamMb = snapped) }
                            selectedInstance?.let {
                                onUpdateInstanceRuntime(it, activeJre, activeRenderer, snapped, activeGc, jvmFlags)
                            }
                        },
                        valueRange = 1024f..8192f,
                        modifier = Modifier.testTag("ram_slider")
                    )

                    Text(
                        text = "-Xms${(activeRam / 2).coerceAtLeast(512)}M -Xmx${activeRam}M ${activeGc.flag}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(GcAlgorithm.entries) { gc ->
                            FilterChip(
                                selected = activeGc == gc,
                                onClick = {
                                    onUpdateSettings { it.copy(defaultGc = gc.name) }
                                    selectedInstance?.let {
                                        onUpdateInstanceRuntime(it, activeJre, activeRenderer, activeRam, gc, jvmFlags)
                                    }
                                },
                                label = { Text(gc.displayName) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = jvmFlags,
                        onValueChange = { jvmFlags = it },
                        label = { Text("Пользовательские JVM-флаги") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            selectedInstance?.let {
                                onUpdateInstanceRuntime(it, activeJre, activeRenderer, activeRam, activeGc, jvmFlags)
                            }
                        },
                        modifier = Modifier.align(Alignment.End),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Применить флаги") }
                }
            }
        }

        // ---- 3. Графический бэкенд ----
        item {
            SectionHeader(
                title = "Графический рендер",
                subtitle = "Трансляция OpenGL в OpenGL ES / Vulkan"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GraphicsRenderer.entries.forEach { renderer ->
                    val selected = activeRenderer == renderer
                    GlassCard(
                        onClick = {
                            onUpdateSettings { it.copy(defaultRenderer = renderer.name) }
                            selectedInstance?.let {
                                onUpdateInstanceRuntime(it, activeJre, renderer, activeRam, activeGc, jvmFlags)
                            }
                        },
                        borderColor = if (selected) StatusWarning else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("renderer_${renderer.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (selected) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(renderer.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        MonolithBadge(text = renderer.apiBackend, color = StatusInfo)
                                    }
                                    Text(renderer.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(renderer.libraryName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- 4. Сенсорный ввод и геймпады ----
        item {
            SectionHeader(title = "Ввод и геймпады")
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Чувствительность камеры: ${"%.1f".format(settings.touchSensitivity)}x", style = MaterialTheme.typography.titleSmall)
                    }
                    Slider(
                        value = settings.touchSensitivity,
                        onValueChange = { v -> onUpdateSettings { it.copy(touchSensitivity = v) } },
                        valueRange = 0.2f..3.0f
                    )
                    Text("Мёртвая зона стика: ${(settings.deadZone * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.deadZone,
                        onValueChange = { v -> onUpdateSettings { it.copy(deadZone = v) } },
                        valueRange = 0.0f..0.3f
                    )
                    SettingToggleRow("Инверсия оси Y", "Для мыши и сенсорного обзора", settings.invertYAxis) { checked ->
                        onUpdateSettings { it.copy(invertYAxis = checked) }
                    }
                    SettingToggleRow("Pointer Capture API", "Захват курсора OTG-мыши", settings.pointerCaptureEnabled) { checked ->
                        onUpdateSettings { it.copy(pointerCaptureEnabled = checked) }
                    }
                    SettingToggleRow("Геймпады (Xbox / DualSense)", "Автомаппинг осей в LWJGL", settings.gamepadSupportEnabled) { checked ->
                        onUpdateSettings { it.copy(gamepadSupportEnabled = checked) }
                    }
                }
            }
        }

        // ---- 5. Кастомизация темы и фона ----
        item {
            SectionHeader(
                title = "Внешний вид лаунчера",
                subtitle = "AMOLED, Dynamic Color, акценты, шрифты и фоны"
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Режим темы", style = MaterialTheme.typography.titleSmall)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ThemeMode.entries) { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode.name,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode.name) } },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }

                    Text("Акцентный цвет", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentPalette.entries.forEach { palette ->
                            val selected = settings.accentPalette == palette.name && !settings.dynamicColorEnabled
                            Surface(
                                onClick = {
                                    onUpdateSettings { it.copy(accentPalette = palette.name, dynamicColorEnabled = false) }
                                },
                                modifier = Modifier.size(48.dp),
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(palette.primaryHex))
                                    )
                                }
                            }
                        }
                    }

                    SettingToggleRow("Dynamic Color (Material You)", "Цвета из системных обоев Android 12+", settings.dynamicColorEnabled) { checked ->
                        onUpdateSettings { it.copy(dynamicColorEnabled = checked) }
                    }

                    Text("Шрифт интерфейса", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FontChoice.entries) { font ->
                            FilterChip(
                                selected = settings.fontChoice == font.name,
                                onClick = { onUpdateSettings { it.copy(fontChoice = font.name) } },
                                label = { Text(font.displayName) }
                            )
                        }
                    }

                    Text("Фон лаунчера", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BackgroundPreset.entries.filter { it != BackgroundPreset.CUSTOM }) { preset ->
                            FilterChip(
                                selected = settings.backgroundPreset == preset.name,
                                onClick = { onUpdateSettings { it.copy(backgroundPreset = preset.name) } },
                                label = { Text(preset.displayName) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = settings.backgroundPreset == BackgroundPreset.CUSTOM.name,
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Галерея") }
                            )
                        }
                    }

                    Text("Размытие фона: ${settings.backgroundBlurDp.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.backgroundBlurDp,
                        onValueChange = { v -> onUpdateSettings { it.copy(backgroundBlurDp = v) } },
                        valueRange = 0f..24f
                    )

                    Text("Затемнение фона: ${(settings.backgroundDimAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.backgroundDimAlpha,
                        onValueChange = { v -> onUpdateSettings { it.copy(backgroundDimAlpha = v) } },
                        valueRange = 0.25f..0.95f
                    )

                    SettingToggleRow("Проверка SHA-1", "Верифицировать файлы Mojang и Modrinth", settings.verifySha1) { checked ->
                        onUpdateSettings { it.copy(verifySha1 = checked) }
                    }
                    SettingToggleRow("Открывать логи при запуске", "Показывать stdout/stderr JVM", settings.showLogOnLaunch) { checked ->
                        onUpdateSettings { it.copy(showLogOnLaunch = checked) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
