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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning

private data class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private val categories = listOf(
    SettingsCategory("Java (JRE)", "8 / 17 / 21 и импорт", Icons.Rounded.DeveloperBoard),
    SettingsCategory("ОЗУ и GC", "Память и JVM-флаги", Icons.Rounded.Memory),
    SettingsCategory("Рендерер", "GL4ES / Zink / ANGLE", Icons.Rounded.Layers),
    SettingsCategory("Ввод", "Сенсор и геймпады", Icons.Rounded.Gamepad),
    SettingsCategory("Тема и фон", "Цвета, шрифт, размытие", Icons.Rounded.Palette)
)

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

    var selectedCategory by remember { mutableIntStateOf(0) }
    var jvmFlags by remember(selectedInstance?.id, selectedInstance?.customJvmArgs) {
        mutableStateOf(selectedInstance?.customJvmArgs ?: "-Dfml.ignoreInvalidMinecraftCertificates=true")
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateSettings {
                it.copy(backgroundPreset = BackgroundPreset.CUSTOM.name, customBackgroundUri = uri.toString())
            }
        }
    }

    val jrePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportJreArchive(uri.lastPathSegment ?: "custom-jre.tar.xz")
    }

    // Двухпанельный горизонтальный экран настроек
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Левая панель категорий
        Column(
            modifier = Modifier
                .width(210.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Настройки",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (selectedInstance != null) {
                Text(
                    text = selectedInstance.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }

            categories.forEachIndexed { idx, cat ->
                val isSelected = selectedCategory == idx
                GlassCard(
                    onClick = { selectedCategory = idx },
                    borderColor = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    backgroundColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            cat.icon,
                            contentDescription = cat.title,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                cat.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                cat.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Правая панель активной категории
        GlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedCategory) {
                    0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Среда Java (OpenJDK)", style = MaterialTheme.typography.titleLarge)
                            OutlinedButton(
                                onClick = { jrePicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("import_jre_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Импорт .tar.xz")
                            }
                        }
                        JreRuntime.entries.forEach { jre ->
                            val selected = activeJre == jre
                            GlassCard(
                                onClick = {
                                    onUpdateSettings { it.copy(defaultJre = jre.name) }
                                    selectedInstance?.let { onUpdateInstanceRuntime(it, jre, activeRenderer, activeRam, activeGc, jvmFlags) }
                                },
                                borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(jre.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        Text(jre.recommendedFor, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (selected) MonolithBadge("ВЫБРАНО", MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    1 -> {
                        Text("Память JVM и сборщик мусора", style = MaterialTheme.typography.titleLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Выделено ОЗУ (-Xmx)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "$activeRam МБ",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = activeRam.toFloat(),
                            onValueChange = { newVal ->
                                val snapped = (newVal / 256f).toInt() * 256
                                onUpdateSettings { it.copy(defaultRamMb = snapped) }
                                selectedInstance?.let { onUpdateInstanceRuntime(it, activeJre, activeRenderer, snapped, activeGc, jvmFlags) }
                            },
                            valueRange = 1024f..8192f,
                            modifier = Modifier.testTag("ram_slider")
                        )
                        Text(
                            "-Xms${(activeRam / 2).coerceAtLeast(512)}M -Xmx${activeRam}M ${activeGc.flag}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GcAlgorithm.entries) { gc ->
                                FilterChip(
                                    selected = activeGc == gc,
                                    onClick = {
                                        onUpdateSettings { it.copy(defaultGc = gc.name) }
                                        selectedInstance?.let { onUpdateInstanceRuntime(it, activeJre, activeRenderer, activeRam, gc, jvmFlags) }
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
                            onClick = { selectedInstance?.let { onUpdateInstanceRuntime(it, activeJre, activeRenderer, activeRam, activeGc, jvmFlags) } },
                            modifier = Modifier.align(Alignment.End),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Применить флаги") }
                    }

                    2 -> {
                        Text("Графический рендер (OpenGL → ES/Vulkan)", style = MaterialTheme.typography.titleLarge)
                        GraphicsRenderer.entries.forEach { renderer ->
                            val selected = activeRenderer == renderer
                            GlassCard(
                                onClick = {
                                    onUpdateSettings { it.copy(defaultRenderer = renderer.name) }
                                    selectedInstance?.let { onUpdateInstanceRuntime(it, activeJre, renderer, activeRam, activeGc, jvmFlags) }
                                },
                                borderColor = if (selected) StatusWarning else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth().testTag("renderer_${renderer.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(renderer.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                            MonolithBadge(renderer.apiBackend, StatusInfo)
                                        }
                                        Text(renderer.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(renderer.libraryName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    3 -> {
                        Text("Сенсорный ввод и геймпады", style = MaterialTheme.typography.titleLarge)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Чувствительность: ${"%.1f".format(settings.touchSensitivity)}x", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.touchSensitivity, onValueChange = { v -> onUpdateSettings { it.copy(touchSensitivity = v) } }, valueRange = 0.2f..3.0f)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Мёртвая зона: ${(settings.deadZone * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.deadZone, onValueChange = { v -> onUpdateSettings { it.copy(deadZone = v) } }, valueRange = 0.0f..0.3f)
                            }
                        }
                        SettingToggleRow("Инверсия оси Y", "Для мыши и сенсорного обзора", settings.invertYAxis) { checked ->
                            onUpdateSettings { it.copy(invertYAxis = checked) }
                        }
                        SettingToggleRow("Pointer Capture API", "Захват курсора OTG-мыши", settings.pointerCaptureEnabled) { checked ->
                            onUpdateSettings { it.copy(pointerCaptureEnabled = checked) }
                        }
                        SettingToggleRow("Геймпады (Xbox / DualSense)", "Автомаппинг осей в LWJGL", settings.gamepadSupportEnabled) { checked ->
                            onUpdateSettings { it.copy(gamepadSupportEnabled = checked) }
                        }
                        SettingToggleRow("Проверка SHA-1", "Верификация файлов Mojang, Modrinth и CurseForge", settings.verifySha1) { checked ->
                            onUpdateSettings { it.copy(verifySha1 = checked) }
                        }
                        SettingToggleRow("Логи при запуске", "Открывать окно stdout/stderr", settings.showLogOnLaunch) { checked ->
                            onUpdateSettings { it.copy(showLogOnLaunch = checked) }
                        }
                    }

                    4 -> {
                        Text("Оформление лаунчера", style = MaterialTheme.typography.titleLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ThemeMode.entries) { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode.name,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode.name) } },
                                    label = { Text(mode.displayName) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            AccentPalette.entries.forEach { palette ->
                                val selected = settings.accentPalette == palette.name && !settings.dynamicColorEnabled
                                Surface(
                                    onClick = { onUpdateSettings { it.copy(accentPalette = palette.name, dynamicColorEnabled = false) } },
                                    modifier = Modifier.size(48.dp),
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(palette.primaryHex)))
                                    }
                                }
                            }
                        }
                        SettingToggleRow("Dynamic Color (Material You)", "Цвета из обоев Android 12+", settings.dynamicColorEnabled) { checked ->
                            onUpdateSettings { it.copy(dynamicColorEnabled = checked) }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(FontChoice.entries) { font ->
                                FilterChip(
                                    selected = settings.fontChoice == font.name,
                                    onClick = { onUpdateSettings { it.copy(fontChoice = font.name) } },
                                    label = { Text(font.displayName) }
                                )
                            }
                        }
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
                                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Галерея") }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Размытие фона: ${settings.backgroundBlurDp.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.backgroundBlurDp, onValueChange = { v -> onUpdateSettings { it.copy(backgroundBlurDp = v) } }, valueRange = 0f..24f)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Затемнение: ${(settings.backgroundDimAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                                Slider(value = settings.backgroundDimAlpha, onValueChange = { v -> onUpdateSettings { it.copy(backgroundDimAlpha = v) } }, valueRange = 0.25f..0.95f)
                            }
                        }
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
