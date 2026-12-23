package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.core.controls.ControlButtonConfig
import com.example.core.controls.ControlLayoutSerializer
import com.example.core.controls.ControlMode
import com.example.core.controls.DefaultControlPresets
import com.example.core.controls.LwjglKeys
import com.example.core.database.InstanceEntity
import com.example.core.model.AccentPalette
import com.example.core.model.FontChoice
import com.example.core.model.ThemeMode
import com.example.core.pojav.PojavCoreBridge
import com.example.core.pojav.PojavCoreStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.MonolithBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MonolithTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Игровой экран Monolith Launcher поверх ядра PojavLauncher.
 *
 * - Подключает реальный Android SurfaceView к JREUtils.setupBridgeWindow(...) и CallbackBridge.
 * - НЕ содержит самодельного рендера кубов/вокселей или симуляции игры.
 * - Пробрасывает касания, кастомные кнопки HUD (Hold/Toggle/Macro/Radial), клавиатуру
 *   и геймпад напрямую в CallbackBridge.sendKeyPress / sendCursorPos / sendMouseButton / sendScroll.
 */
class GameActivity : ComponentActivity() {

    private val gameLogs = mutableStateListOf<String>()
    private var jvmStarted = false
    private var surfaceReady = false
    private var touchSensitivity = 1.0f
    private var invertYAxis = false
    private var deadZone = 0.08f
    private var cursorX = 640f
    private var cursorY = 360f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enableEdgeToEdge()
        enterImmersiveMode()

        val app = application as MonolithApplication
        val instanceId = intent.getStringExtra(EXTRA_INSTANCE_ID)
        val coreStatus = PojavCoreBridge.inspectCore(this)
        addLog("[GAME] Инициализация GameActivity")
        addLog("[POJAV] ${coreStatus.summary}")

        setContent {
            var activeInstance by remember { mutableStateOf<InstanceEntity?>(null) }
            var hudButtons by remember { mutableStateOf(DefaultControlPresets.standardPreset()) }
            var themeMode by remember { mutableStateOf(ThemeMode.DARK) }
            var accentPalette by remember { mutableStateOf(AccentPalette.JADE) }
            var fontChoice by remember { mutableStateOf(FontChoice.SPACE_GROTESK) }
            var showLogs by remember { mutableStateOf(!coreStatus.isReadyForRealLaunch) }

            LaunchedEffect(instanceId) {
                val settings = app.database.settingsDao().get()
                if (settings != null) {
                    themeMode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.DARK)
                    accentPalette = runCatching { AccentPalette.valueOf(settings.accentPalette) }.getOrDefault(AccentPalette.JADE)
                    fontChoice = runCatching { FontChoice.valueOf(settings.fontChoice) }.getOrDefault(FontChoice.SPACE_GROTESK)
                    touchSensitivity = settings.touchSensitivity
                    invertYAxis = settings.invertYAxis
                    deadZone = settings.deadZone
                }

                val instances = app.database.instanceDao().observeAll().first()
                val selected = instances.firstOrNull { it.id == instanceId }
                    ?: instances.firstOrNull { it.isSelected }
                    ?: instances.firstOrNull()
                activeInstance = selected

                val layouts = app.database.controlLayoutDao().observeAll().first()
                val activeLayout = layouts.firstOrNull { it.isActive } ?: layouts.firstOrNull()
                if (activeLayout != null) {
                    val parsed = ControlLayoutSerializer.fromJson(activeLayout.buttonsJson)
                    if (parsed.isNotEmpty()) hudButtons = parsed
                }

                if (selected != null && !jvmStarted) {
                    jvmStarted = true
                    startPojavJvm(app, selected)
                }
            }

            MonolithTheme(
                themeMode = themeMode,
                accentPalette = accentPalette,
                fontChoice = fontChoice
            ) {
                GameSurfaceScreen(
                    instance = activeInstance,
                    coreStatus = coreStatus,
                    buttons = hudButtons,
                    logs = gameLogs,
                    showLogs = showLogs,
                    onToggleLogs = { showLogs = !showLogs },
                    onSurfaceCreated = { holder, width, height ->
                        surfaceReady = true
                        cursorX = width / 2f
                        cursorY = height / 2f
                        val bound = PojavCoreBridge.setupBridgeWindow(holder.surface)
                        PojavCoreBridge.sendUpdateWindowSize(width, height)
                        PojavCoreBridge.setInputReady(true)
                        addLog(
                            if (bound) "[SURFACE] ANativeWindow передан в JREUtils.setupBridgeWindow ($width×$height)"
                            else "[SURFACE] SurfaceView готов ($width×$height) — ожидание libpojavexec.so"
                        )
                    },
                    onSurfaceChanged = { width, height ->
                        PojavCoreBridge.sendUpdateWindowSize(width, height)
                    },
                    onSurfaceDestroyed = {
                        surfaceReady = false
                        PojavCoreBridge.setInputReady(false)
                        PojavCoreBridge.releaseBridgeWindow()
                        addLog("[SURFACE] BridgeWindow освобождён")
                    },
                    onLookDelta = { dx, dy ->
                        val signY = if (invertYAxis) -1f else 1f
                        cursorX += dx * touchSensitivity
                        cursorY += dy * touchSensitivity * signY
                        PojavCoreBridge.sendCursorPos(cursorX, cursorY)
                    },
                    onHudLog = { msg -> addLog(msg) },
                    onExit = { finish() }
                )
            }
        }
    }

    private suspend fun startPojavJvm(app: MonolithApplication, instance: InstanceEntity) {
        val account = withContext(Dispatchers.IO) {
            val all = app.database.accountDao().observeAll().first()
            all.firstOrNull { it.isActive } ?: all.firstOrNull()
        }
        val token = account?.tokenKeyAlias?.takeIf { it.isNotBlank() }?.let { app.tokenVault.readToken(it) }
        val rootDir = File(filesDir, "monolith").apply { mkdirs() }
        val mainClass = when (instance.loaderType) {
            "FABRIC" -> "net.fabricmc.loader.impl.launch.knot.KnotClient"
            "QUILT" -> "org.quiltmc.loader.impl.launch.knot.KnotClient"
            else -> "net.minecraft.client.main.Main"
        }

        val spec = PojavCoreBridge.buildLaunchSpec(
            context = this,
            instance = instance,
            account = account,
            accessToken = token,
            mainClass = mainClass,
            rootDir = rootDir
        )

        addLog("[LAUNCH] Профиль: ${instance.name} | MC ${instance.mcVersion} | ${instance.loaderType}")
        addLog("[LAUNCH] Аккаунт: ${account?.username ?: "Player"} (${account?.accountType ?: "OFFLINE"})")

        thread(name = "PojavLauncherJVM") {
            PojavCoreBridge.launchJavaVM(this@GameActivity, spec) { line ->
                runOnUiThread { addLog(line) }
            }.onFailure { err ->
                runOnUiThread { addLog("[STATUS] ${err.message}") }
            }
        }
    }

    // ---- Проброс физической клавиатуры и геймпада напрямую в CallbackBridge ----
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val lwjglCode = androidKeyToLwjgl(event.keyCode)
        if (lwjglCode != null && (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)) {
            val isDown = event.action == KeyEvent.ACTION_DOWN
            if (isDown && event.repeatCount == 0 || !isDown) {
                PojavCoreBridge.sendKeyPress(lwjglCode, event.unicodeChar.toChar(), isDown)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (isJoystick && event.action == MotionEvent.ACTION_MOVE) {
            val rx = applyDeadZone(event.getAxisValue(MotionEvent.AXIS_Z))
            val ry = applyDeadZone(event.getAxisValue(MotionEvent.AXIS_RZ))
            if (rx != 0f || ry != 0f) {
                val signY = if (invertYAxis) -1f else 1f
                cursorX += rx * 14f * touchSensitivity
                cursorY += ry * 14f * touchSensitivity * signY
                PojavCoreBridge.sendCursorPos(cursorX, cursorY)
            }
            val scrollY = applyDeadZone(event.getAxisValue(MotionEvent.AXIS_VSCROLL))
            if (scrollY != 0f) {
                PojavCoreBridge.sendScroll(0.0, scrollY.toDouble())
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun applyDeadZone(value: Float): Float =
        if (kotlin.math.abs(value) < deadZone) 0f else value

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun addLog(line: String) {
        if (gameLogs.size > 200) gameLogs.removeAt(0)
        gameLogs.add(line)
    }

    private fun androidKeyToLwjgl(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> LwjglKeys.KEY_W
        KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> LwjglKeys.KEY_A
        KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> LwjglKeys.KEY_S
        KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> LwjglKeys.KEY_D
        KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> LwjglKeys.KEY_SPACE
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_BUTTON_THUMBL -> LwjglKeys.KEY_LEFT_SHIFT
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_BUTTON_THUMBR -> LwjglKeys.KEY_LEFT_CONTROL
        KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_BUTTON_Y -> LwjglKeys.KEY_E
        KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_BUTTON_X -> LwjglKeys.KEY_Q
        KeyEvent.KEYCODE_F -> LwjglKeys.KEY_F
        KeyEvent.KEYCODE_T -> LwjglKeys.KEY_T
        KeyEvent.KEYCODE_TAB -> LwjglKeys.KEY_TAB
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_START -> LwjglKeys.KEY_ESC
        KeyEvent.KEYCODE_F3 -> LwjglKeys.KEY_F3
        KeyEvent.KEYCODE_F5 -> LwjglKeys.KEY_F5
        else -> null
    }

    companion object {
        const val EXTRA_INSTANCE_ID = "extra_instance_id"

        fun createIntent(context: Context, instanceId: String): Intent =
            Intent(context, GameActivity::class.java).apply {
                putExtra(EXTRA_INSTANCE_ID, instanceId)
            }
    }
}

@Composable
private fun GameSurfaceScreen(
    instance: InstanceEntity?,
    coreStatus: PojavCoreStatus,
    buttons: List<ControlButtonConfig>,
    logs: List<String>,
    showLogs: Boolean,
    onToggleLogs: () -> Unit,
    onSurfaceCreated: (SurfaceHolder, Int, Int) -> Unit,
    onSurfaceChanged: (Int, Int) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onHudLog: (String) -> Unit,
    onExit: () -> Unit
) {
    val toggled = remember { mutableStateMapOf<String, Boolean>() }
    var radialOpen by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()

        // Настоящий Android SurfaceView, подключаемый напрямую к JREUtils.setupBridgeWindow()
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            val frame = holder.surfaceFrame
                            onSurfaceCreated(holder, frame.width().coerceAtLeast(1), frame.height().coerceAtLeast(1))
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            onSurfaceChanged(width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            onSurfaceDestroyed()
                        }
                    })
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onLookDelta(drag.x, drag.y)
                    }
                }
        )

        // Если ядро PojavLauncher (libpojavexec.so) ещё не подключено в сборке, показываем честный статус-экран (без симуляции игры!)
        if (!coreStatus.isReadyForRealLaunch) {
            GlassCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.58f),
                borderColor = StatusWarning.copy(alpha = 0.6f),
                backgroundColor = Color(0xE80D1117)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ожидание нативного ядра PojavLauncher",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "Самодельный рендер отключён. Подключите модуль PojavLauncher (JNI/C++ и бинарники OpenJDK/LWJGL) в Android Studio:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB8C4D4)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CoreCheckItem("JREUtils", coreStatus.hasJreUtils)
                        CoreCheckItem("CallbackBridge", coreStatus.hasCallbackBridge)
                        CoreCheckItem("libpojavexec.so", coreStatus.hasLibPojavExec)
                        CoreCheckItem("libgl4es", coreStatus.hasLibGl4es)
                    }
                }
            }
        }

        // Компактная верхняя панель управления
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MonolithBadge(
                text = "${instance?.mcVersion ?: "MC"} • ${instance?.loaderType ?: "VANILLA"} • ${instance?.renderer ?: "GL4ES"}",
                color = if (coreStatus.isReadyForRealLaunch) StatusSuccess else StatusWarning
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onToggleLogs,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text(if (showLogs) "Скрыть логи" else "Логи", color = Color.White)
                }
                Button(
                    onClick = onExit,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("game_exit_button")
                ) {
                    Text("Выход")
                }
            }
        }

        // Наложенное радиальное меню быстрого доступа (LWJGL 1..6)
        AnimatedVisibility(
            visible = radialOpen,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                for (slot in 1..6) {
                    val angle = (slot - 1) * (Math.PI * 2 / 6.0)
                    val ox = (cos(angle) * 76).roundToInt()
                    val oy = (sin(angle) * 76).roundToInt()
                    val key1 = 49 // GLFW_KEY_1
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(ox, oy) }
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color(0xE6141B24))
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .clickable {
                                val key = key1 + (slot - 1)
                                PojavCoreBridge.sendKeyPress(key, isDown = true)
                                PojavCoreBridge.sendKeyPress(key, isDown = false)
                                onHudLog("[CallbackBridge] RADIAL slot #$slot (LWJGL=$key)")
                                radialOpen = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$slot", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Конструкторные кнопки HUD поверх SurfaceView -> напрямую в CallbackBridge
        buttons.forEach { btn ->
            val isToggled = toggled[btn.id] == true
            val corner = btn.cornerRadiusPercent.coerceIn(0, 50)
            val wPx = with(density) { btn.widthDp.dp.toPx() }
            val hPx = with(density) { btn.heightDp.dp.toPx() }
            val xPx = (btn.xFraction * containerW - wPx / 2f).coerceIn(0f, (containerW - wPx).coerceAtLeast(0f))
            val yPx = (btn.yFraction * containerH - hPx / 2f).coerceIn(0f, (containerH - hPx).coerceAtLeast(0f))

            Box(
                modifier = Modifier
                    .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                    .size(btn.widthDp.dp, btn.heightDp.dp)
                    .clip(RoundedCornerShape(percent = corner))
                    .background(
                        if (isToggled) Color(btn.borderColorHex).copy(alpha = 0.45f)
                        else Color(btn.colorHex).copy(alpha = btn.opacity * 0.8f)
                    )
                    .border(1.5.dp, Color(btn.borderColorHex), RoundedCornerShape(percent = corner))
                    .pointerInput(btn.id, btn.mode, btn.keyCode, btn.secondaryKeyCode, btn.isMouseButton) {
                        detectTapGestures(
                            onPress = {
                                when (btn.mode) {
                                    ControlMode.RADIAL.name -> {
                                        radialOpen = !radialOpen
                                        tryAwaitRelease()
                                    }
                                    ControlMode.TOGGLE.name -> {
                                        val next = !(toggled[btn.id] ?: false)
                                        toggled[btn.id] = next
                                        PojavCoreBridge.sendKeyPress(btn.keyCode, isDown = next)
                                        onHudLog("[CallbackBridge] TOGGLE ${btn.label} (${btn.keyCode}) = $next")
                                        tryAwaitRelease()
                                    }
                                    else -> {
                                        if (btn.isMouseButton) {
                                            PojavCoreBridge.sendMouseButton(btn.keyCode, true)
                                            if (btn.secondaryKeyCode != 0) PojavCoreBridge.sendKeyPress(btn.secondaryKeyCode, isDown = true)
                                            tryAwaitRelease()
                                            PojavCoreBridge.sendMouseButton(btn.keyCode, false)
                                            if (btn.secondaryKeyCode != 0) PojavCoreBridge.sendKeyPress(btn.secondaryKeyCode, isDown = false)
                                        } else {
                                            PojavCoreBridge.sendKeyPress(btn.keyCode, isDown = true)
                                            if (btn.secondaryKeyCode != 0) PojavCoreBridge.sendKeyPress(btn.secondaryKeyCode, isDown = true)
                                            tryAwaitRelease()
                                            PojavCoreBridge.sendKeyPress(btn.keyCode, isDown = false)
                                            if (btn.secondaryKeyCode != 0) PojavCoreBridge.sendKeyPress(btn.secondaryKeyCode, isDown = false)
                                        }
                                    }
                                }
                            }
                        )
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

        // Выдвижная панель логов JVM / PojavLauncher
        AnimatedVisibility(
            visible = showLogs,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(172.dp)
                .padding(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xDF070A0E)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Логи PojavLauncher / JREUtils", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        IconButton(onClick = onToggleLogs) {
                            Icon(Icons.Rounded.Close, contentDescription = "Скрыть логи", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(logs) { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = when {
                                    line.contains("ERROR") || line.contains("STATUS") -> StatusWarning
                                    line.contains("передан") -> StatusSuccess
                                    else -> Color(0xFFD0DAE5)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoreCheckItem(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (ok) StatusSuccess else StatusError,
            modifier = Modifier.size(14.dp)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
