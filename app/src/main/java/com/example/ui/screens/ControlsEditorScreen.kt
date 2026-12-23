package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.controls.ControlButtonConfig
import com.example.core.controls.ControlMode
import com.example.core.controls.LwjglKeys
import com.example.core.database.ControlLayoutEntity
import com.example.ui.components.GlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlsEditorScreen(
    buttons: List<ControlButtonConfig>,
    presets: List<ControlLayoutEntity>,
    onUpdateButtons: (List<ControlButtonConfig>) -> Unit,
    onSaveLayout: (String, List<ControlButtonConfig>) -> Unit,
    onApplyPreset: (ControlLayoutEntity) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onTestOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var selectedId by remember { mutableStateOf<String?>(null) }
    var snapToGrid by remember { mutableStateOf(true) }
    var showInspector by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val selectedButton = buttons.firstOrNull { it.id == selectedId }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onExportJson().toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "JSON раскладка сохранена", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!text.isNullOrBlank()) onImportJson(text)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Компактная горизонтальная панель инструментов для максимальной площади холста
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "HUD",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(presets, key = { it.id }) { preset ->
                    FilterChip(
                        selected = preset.isActive,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(preset.name, maxLines = 1) }
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Monolith Controls JSON", onExportJson()))
                            Toast.makeText(context, "JSON скопирован", Toast.LENGTH_SHORT).show()
                        },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("JSON") }
                    )
                }
            }

            IconButton(
                onClick = { snapToGrid = !snapToGrid },
                modifier = Modifier.testTag("hud_snap_grid_button")
            ) {
                Icon(
                    Icons.Rounded.GridOn,
                    contentDescription = "Сетка",
                    tint = if (snapToGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    val newBtn = ControlButtonConfig(
                        id = "btn_${UUID.randomUUID().toString().take(6)}",
                        label = "F3",
                        keyCode = LwjglKeys.KEY_F3,
                        xFraction = 0.5f,
                        yFraction = 0.5f,
                        widthDp = 54f,
                        heightDp = 54f,
                        borderColorHex = 0xFF56CCF2
                    )
                    onUpdateButtons(buttons + newBtn)
                    selectedId = newBtn.id
                    showInspector = true
                },
                modifier = Modifier.testTag("hud_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить кнопку")
            }
            IconButton(
                onClick = {
                    if (selectedButton != null) showInspector = true
                    else Toast.makeText(context, "Выберите кнопку на холсте", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Свойства кнопки")
            }
            IconButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                modifier = Modifier.testTag("hud_import_button")
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = "Импорт JSON")
            }
            IconButton(
                onClick = { exportLauncher.launch("monolith_controls.json") },
                modifier = Modifier.testTag("hud_export_button")
            ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Экспорт JSON")
            }
            IconButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.testTag("hud_save_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = "Сохранить", tint = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = onTestOverlay,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("hud_test_overlay_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Тест")
            }
        }

        // Полноширинный горизонтальный холст 1:1 к игровому экрану Minecraft
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            backgroundColor = Color(0xFF0A0D12).copy(alpha = 0.92f)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hud_editor_canvas")
            ) {
                val containerW = constraints.maxWidth.toFloat()
                val containerH = constraints.maxHeight.toFloat()

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridStep = 44f
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = Color.White.copy(alpha = if (snapToGrid) 0.08f else 0.03f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += gridStep
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color.White.copy(alpha = if (snapToGrid) 0.08f else 0.03f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += gridStep
                    }
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(cx - 12f, cy), Offset(cx + 12f, cy), 2f)
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(cx, cy - 12f), Offset(cx, cy + 12f), 2f)
                }

                buttons.forEach { btn ->
                    val widthPx = with(density) { btn.widthDp.dp.toPx() }
                    val heightPx = with(density) { btn.heightDp.dp.toPx() }
                    val xPx = (btn.xFraction * containerW - widthPx / 2f).coerceIn(0f, (containerW - widthPx).coerceAtLeast(0f))
                    val yPx = (btn.yFraction * containerH - heightPx / 2f).coerceIn(0f, (containerH - heightPx).coerceAtLeast(0f))
                    val isSelected = btn.id == selectedId
                    val corner = btn.cornerRadiusPercent.coerceIn(0, 50)

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                            .size(btn.widthDp.dp, btn.heightDp.dp)
                            .clip(RoundedCornerShape(percent = corner))
                            .background(Color(btn.colorHex).copy(alpha = btn.opacity))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.5.dp,
                                color = if (isSelected) Color.White else Color(btn.borderColorHex).copy(alpha = 0.9f),
                                shape = RoundedCornerShape(percent = corner)
                            )
                            .pointerInput(btn.id, snapToGrid, containerW, containerH) {
                                detectDragGestures(
                                    onDragStart = { selectedId = btn.id },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        val current = buttons.firstOrNull { it.id == btn.id } ?: return@detectDragGestures
                                        var nextX = (current.xFraction * containerW + drag.x) / containerW
                                        var nextY = (current.yFraction * containerH + drag.y) / containerH
                                        if (snapToGrid) {
                                            nextX = (nextX * 40f).roundToInt() / 40f
                                            nextY = (nextY * 24f).roundToInt() / 24f
                                        }
                                        val clamped = current.copy(
                                            xFraction = nextX.coerceIn(0.04f, 0.96f),
                                            yFraction = nextY.coerceIn(0.06f, 0.94f)
                                        )
                                        onUpdateButtons(buttons.map { if (it.id == btn.id) clamped else it })
                                    }
                                )
                            }
                            .clickable {
                                selectedId = btn.id
                                showInspector = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = btn.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                            if (btn.mode == ControlMode.TOGGLE.name) {
                                Text("TGL", style = MaterialTheme.typography.labelSmall, color = Color(btn.borderColorHex))
                            } else if (btn.mode == ControlMode.RADIAL.name) {
                                Text("RAD", style = MaterialTheme.typography.labelSmall, color = Color(btn.borderColorHex))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInspector && selectedButton != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showInspector = false }, sheetState = sheetState) {
            ButtonInspectorSheet(
                button = selectedButton,
                onChange = { updated -> onUpdateButtons(buttons.map { if (it.id == updated.id) updated else it }) },
                onDelete = {
                    onUpdateButtons(buttons.filterNot { it.id == selectedButton.id })
                    selectedId = null
                    showInspector = false
                },
                onClose = { showInspector = false }
            )
        }
    }

    if (showSaveDialog) {
        var layoutName by remember { mutableStateOf(presets.firstOrNull { it.isActive }?.name ?: "Моя раскладка") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Сохранить раскладку") },
            text = {
                OutlinedTextField(
                    value = layoutName,
                    onValueChange = { layoutName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onSaveLayout(layoutName, buttons); showSaveDialog = false }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun ButtonInspectorSheet(
    button: ControlButtonConfig,
    onChange: (ControlButtonConfig) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val borderColors = listOf(0xFF2EE59D, 0xFFF5A623, 0xFF56CCF2, 0xFFFF5E7E, 0xFFB388FF, 0xFF9AA5B4)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Настройка кнопки «${button.label}»", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Удалить кнопку", tint = MaterialTheme.colorScheme.error)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = button.label,
                onValueChange = { onChange(button.copy(label = it.take(6))) },
                label = { Text("Текст") },
                singleLine = true,
                modifier = Modifier.weight(0.4f)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(0.6f)) {
                items(ControlMode.entries) { mode ->
                    FilterChip(
                        selected = button.mode == mode.name,
                        onClick = { onChange(button.copy(mode = mode.name)) },
                        label = { Text(mode.displayName) }
                    )
                }
            }
        }

        Text("LWJGL: ${LwjglKeys.labelFor(button.keyCode, button.isMouseButton)}", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LwjglKeys.allOptions) { (code, title) ->
                FilterChip(
                    selected = !button.isMouseButton && button.keyCode == code,
                    onClick = { onChange(button.copy(isMouseButton = false, keyCode = code)) },
                    label = { Text(title.substringBefore(" ")) }
                )
            }
            items(LwjglKeys.mouseOptions) { (code, title) ->
                FilterChip(
                    selected = button.isMouseButton && button.keyCode == code,
                    onClick = { onChange(button.copy(isMouseButton = true, keyCode = code)) },
                    label = { Text(title.substringBefore(" ")) }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ширина: ${button.widthDp.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                Slider(value = button.widthDp, onValueChange = { onChange(button.copy(widthDp = it)) }, valueRange = 42f..120f)
                Text("Прозрачность: ${(button.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = button.opacity, onValueChange = { onChange(button.copy(opacity = it)) }, valueRange = 0.25f..1f)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Высота: ${button.heightDp.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                Slider(value = button.heightDp, onValueChange = { onChange(button.copy(heightDp = it)) }, valueRange = 42f..120f)
                Text("Скругление: ${button.cornerRadiusPercent}%", style = MaterialTheme.typography.labelMedium)
                Slider(value = button.cornerRadiusPercent.toFloat(), onValueChange = { onChange(button.copy(cornerRadiusPercent = it.toInt())) }, valueRange = 0f..50f)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                borderColors.forEach { hex ->
                    val selected = button.borderColorHex == hex
                    Surface(
                        onClick = { onChange(button.copy(borderColorHex = hex)) },
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(Color(hex)))
                        }
                    }
                }
            }
            Button(onClick = onClose, shape = RoundedCornerShape(12.dp)) { Text("Готово") }
        }
        Spacer(Modifier.height(12.dp))
    }
}
