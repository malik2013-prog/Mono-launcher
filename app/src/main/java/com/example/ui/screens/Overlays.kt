package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.database.AccountEntity
import com.example.core.model.SkinVariant
import com.example.core.network.DeviceCodeResponse
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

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
    var authTab by remember { mutableIntStateOf(0) }
    var offlineName by remember { mutableStateOf("") }
    var skinVariant by remember { mutableStateOf(SkinVariant.STEVE) }
    var elyLogin by remember { mutableStateOf("") }
    var elyPassword by remember { mutableStateOf("") }
    var elyServer by remember { mutableStateOf("https://authserver.ely.by/auth") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(14.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Менеджер аккаунтов",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }

                // Горизонтальное разделение: слева список аккаунтов, справа форма входа
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Сохранённые аккаунты", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        accounts.forEach { acc ->
                            GlassCard(
                                onClick = { onSelectAccount(acc.id) },
                                borderColor = if (acc.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.AccountCircle,
                                            contentDescription = null,
                                            tint = if (acc.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(acc.username, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                                MonolithBadge(
                                                    text = acc.accountType,
                                                    color = when (acc.accountType) {
                                                        "MICROSOFT" -> StatusSuccess
                                                        "ELYBY" -> StatusInfo
                                                        else -> StatusWarning
                                                    }
                                                )
                                            }
                                            Text("UUID: ${acc.uuid.take(16)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (acc.isActive) Icon(Icons.Rounded.CheckCircle, contentDescription = "Активен", tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                    if (accounts.size > 1) {
                                        IconButton(onClick = { onDeleteAccount(acc.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val tabs = listOf("Офлайн", "Microsoft", "Ely.by")
                            tabs.forEachIndexed { idx, label ->
                                SegmentedButton(
                                    selected = authTab == idx,
                                    onClick = { authTab = idx },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                                ) { Text(label, maxLines = 1) }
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
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SkinVariant.entries.forEach { variant ->
                                        FilterChip(selected = skinVariant == variant, onClick = { skinVariant = variant }, label = { Text(variant.displayName) })
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (offlineName.isNotBlank()) {
                                            onAddOffline(offlineName, skinVariant.name)
                                            offlineName = ""
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("Создать (UUIDv3)") }
                            }
                            1 -> {
                                Text(
                                    "OAuth 2.0 Device Code → Xbox Live → XSTS → Minecraft Services (AES-256-GCM).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (msDeviceCode != null) {
                                    GlassCard(borderColor = StatusSuccess, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Код устройства:", style = MaterialTheme.typography.labelMedium)
                                            Text(msDeviceCode.userCode, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily, color = StatusSuccess))
                                            Text("Введите на ${msDeviceCode.verificationUri}", style = MaterialTheme.typography.bodySmall)
                                            TextButton(onClick = onDismissDeviceCode) { Text("Скрыть") }
                                        }
                                    }
                                } else {
                                    Button(onClick = onStartMicrosoft, enabled = !authBusy, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                        if (authBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        else Text("Войти через Microsoft")
                                    }
                                }
                            }
                            2 -> {
                                OutlinedTextField(value = elyServer, onValueChange = { elyServer = it }, label = { Text("authlib-injector URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = elyLogin, onValueChange = { elyLogin = it }, label = { Text("Логин") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = elyPassword, onValueChange = { elyPassword = it }, label = { Text("Пароль") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Button(
                                    onClick = { onSignInElyBy(elyLogin, elyPassword, elyServer) },
                                    enabled = !authBusy && elyLogin.isNotBlank() && elyPassword.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    if (authBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Text("Войти через Ely.by")
                                }
                            }
                        }

                        if (!authError.isNullOrBlank()) {
                            Text(authError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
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
