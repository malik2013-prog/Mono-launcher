package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.controls.ControlButtonConfig
import com.example.core.controls.ControlMode
import com.example.core.database.AccountEntity
import com.example.core.database.InstanceEntity
import com.example.core.model.SkinVariant
import com.example.core.network.DeviceCodeResponse
import com.example.runtime.JRELauncher
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManagerSheet(
    accounts: List<AccountEntity>,
    msDeviceCode: DeviceCodeResponse?,
    authBusy: Boolean,
    authError: String?,
    onAddOffline: (String, String) -> Unit,
    onStartMicrosoft: () -> Unit,
    onDismissDeviceCode: () -> Unit,
    onSignInElyBy: (String, String, String) -> Unit,
    onSelectAccount: (String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var authTab by remember { mutableIntStateOf(0) }
    var offlineName by remember { mutableStateOf("") }
    var skinVariant by remember { mutableStateOf(SkinVariant.STEVE) }
    var elyLogin by remember { mutableStateOf("") }
    var elyPassword by remember { mutableStateOf("") }
    var elyServer by remember { mutableStateOf("https://authserver.ely.by/auth") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Менеджер аккаунтов",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )

            // Сохранённые аккаунты
            accounts.forEach { acc ->
                GlassCard(
                    onClick = { onSelectAccount(acc.id) },
                    borderColor = if (acc.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = if (acc.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(acc.username, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    MonolithBadge(
                                        text = acc.accountType,
                                        color = when (acc.accountType) {
                                            "MICROSOFT" -> StatusSuccess
                                            "ELYBY" -> StatusInfo
                                            else -> StatusWarning
                                        }
                                    )
                                }
                                Text(
                                    text = "UUID: ${acc.uuid.take(18)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (acc.isActive) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Активен", tint = StatusSuccess)
                        }
                        if (accounts.size > 1) {
                            IconButton(onClick = { onDeleteAccount(acc.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить аккаунт", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Офлайн", "Microsoft", "Ely.by")
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = authTab == idx,
                        onClick = { authTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                    ) { Text(label) }
                }
            }

            when (authTab) {
                0 -> {
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it },
                        label = { Text("Никнейм (до 16 символов)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkinVariant.entries.forEach { variant ->
                            FilterChip(
                                selected = skinVariant == variant,
                                onClick = { skinVariant = variant },
                                label = { Text(variant.displayName) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (offlineName.isNotBlank()) {
                                onAddOffline(offlineName, skinVariant.name)
                                offlineName = ""
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) { Text("Создать офлайн-аккаунт (UUIDv3)") }
                }
                1 -> {
                    Text(
                        text = "Цепочка OAuth 2.0 Device Code → Xbox Live → XSTS → Minecraft Services. Токены шифруются AES-256-GCM в Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (msDeviceCode != null) {
                        GlassCard(borderColor = StatusSuccess, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Код устройства Microsoft:", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = msDeviceCode.userCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        color = StatusSuccess
                                    )
                                )
                                Text(
                                    text = "Откройте ${msDeviceCode.verificationUri} и введите этот код.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = onDismissDeviceCode) { Text("Скрыть") }
                            }
                        }
                    } else {
                        Button(
                            onClick = onStartMicrosoft,
                            enabled = !authBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (authBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Войти через Microsoft")
                        }
                    }
                }
                2 -> {
                    OutlinedTextField(
                        value = elyServer,
                        onValueChange = { elyServer = it },
                        label = { Text("Сервер authlib-injector") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = elyLogin,
                        onValueChange = { elyLogin = it },
                        label = { Text("Email или ник Ely.by") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = elyPassword,
                        onValueChange = { elyPassword = it },
                        label = { Text("Пароль") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSignInElyBy(elyLogin, elyPassword, elyServer) },
                        enabled = !authBusy && elyLogin.isNotBlank() && elyPassword.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (authBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Войти через Ely.by")
                    }
                }
            }

            if (!authError.isNullOrBlank()) {
                Text(authError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LogConsoleDialog(
    logLines: List<String>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF070A0E)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF12171F))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("JVM stdout / stderr", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Row {
                        TextButton(onClick = onClear) { Text("Очистить") }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть консоль", tint = Color.White)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logLines) { line ->
                        val color = when {
                            line.contains("[ERROR]") || line.contains("ERR") || line.contains("FAIL") -> Color(0xFFFF6B81)
                            line.contains("[SHA-1] OK") || line.contains("[DONE]") -> Color(0xFF2EE59D)
                            line.contains("[WARN]") -> Color(0xFFF5A623)
                            line.contains("[MOJANG]") || line.contains("[MODRINTH]") -> Color(0xFF56CCF2)
                            else -> Color(0xFFD0DAE5)
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = color
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GamePlayOverlay(
    instance: InstanceEntity?,
    buttons: List<ControlButtonConfig>,
    touchSensitivity: Float,
    onLogEvent: (String) -> Unit,
    onOpenLogs: () -> Unit,
    onClose: () -> Unit
) {
    val toggledState = remember { mutableStateMapOf<String, Boolean>() }
    var radialOpen by remember { mutableStateOf(false) }
    var activeHotbarSlot by remember { mutableIntStateOf(1) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A1216), Color(0xFF0F1922), Color(0xFF080C10))
                    )
                )
                .pointerInput(touchSensitivity) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        JRELauncher.sendCursorDeltaSafely(
                            (drag.x * touchSensitivity).toDouble(),
                            (drag.y * touchSensitivity).toDouble()
                        )
                    }
                }
        ) {
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()

            // Имитация игрового вьюпорта с прицелом (ANativeWindow Surface подключается здесь)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx - 14f, cy), Offset(cx + 14f, cy), 2.5f)
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx, cy - 14f), Offset(cx, cy + 14f), 2.5f)
            }

            // Верхний HUD телеметрии
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonolithBadge(
                    text = "${instance?.mcVersion ?: "MC"} • ${instance?.renderer ?: "GL4ES"} • ${instance?.ramMb ?: 4096}M",
                    color = StatusSuccess
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenLogs) {
                        Text("Логи", color = Color.White)
                    }
                    Button(
                        onClick = onClose,
                        modifier = Modifier.testTag("overlay_exit_button")
                    ) {
                        Text("Выход")
                    }
                }
            }

            // Хотбар снизу
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (slot in 1..9) {
                    val selected = activeHotbarSlot == slot
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.Transparent)
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                activeHotbarSlot = slot
                                onLogEvent("[LWJGL] Выбран слот хотбара $slot")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$slot",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Радиальное меню быстрого выбора слотов
            AnimatedVisibility(
                visible = radialOpen,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                    for (slot in 1..6) {
                        val angle = (slot - 1) * (Math.PI * 2 / 6.0)
                        val ox = (cos(angle) * 76).roundToInt()
                        val oy = (sin(angle) * 76).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(ox, oy) }
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xE6141B24))
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable {
                                    activeHotbarSlot = slot
                                    radialOpen = false
                                    onLogEvent("[RADIAL] Быстрый слот #$slot")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$slot", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Наложенные кнопки управления LWJGL
            val overlayDensity = androidx.compose.ui.platform.LocalDensity.current
            buttons.forEach { btn ->
                val isToggled = toggledState[btn.id] == true
                val corner = btn.cornerRadiusPercent.coerceIn(0, 50)
                val wPx = with(overlayDensity) { btn.widthDp.dp.toPx() }
                val hPx = with(overlayDensity) { btn.heightDp.dp.toPx() }
                val xPx = (btn.xFraction * containerW - wPx / 2f).coerceIn(0f, (containerW - wPx).coerceAtLeast(0f))
                val yPx = (btn.yFraction * containerH - hPx / 2f).coerceIn(0f, (containerH - hPx).coerceAtLeast(0f))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .size(btn.widthDp.dp, btn.heightDp.dp)
                        .clip(RoundedCornerShape(percent = corner))
                        .background(
                            if (isToggled) Color(btn.borderColorHex).copy(alpha = 0.45f)
                            else Color(btn.colorHex).copy(alpha = btn.opacity * 0.85f)
                        )
                        .border(1.5.dp, Color(btn.borderColorHex), RoundedCornerShape(percent = corner))
                        .clickable {
                            when (btn.mode) {
                                ControlMode.RADIAL.name -> radialOpen = !radialOpen
                                ControlMode.TOGGLE.name -> {
                                    val next = !(toggledState[btn.id] ?: false)
                                    toggledState[btn.id] = next
                                    JRELauncher.sendKeySafely(btn.keyCode, next)
                                    onLogEvent("[LWJGL] TOGGLE ${btn.label} (${btn.keyCode}) = $next")
                                }
                                else -> {
                                    if (btn.isMouseButton) {
                                        JRELauncher.sendMouseButtonSafely(btn.keyCode, true)
                                        JRELauncher.sendMouseButtonSafely(btn.keyCode, false)
                                    } else {
                                        JRELauncher.sendKeySafely(btn.keyCode, true)
                                        JRELauncher.sendKeySafely(btn.keyCode, false)
                                    }
                                    onLogEvent("[LWJGL] PRESS ${btn.label} (code=${btn.keyCode})")
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = btn.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}
