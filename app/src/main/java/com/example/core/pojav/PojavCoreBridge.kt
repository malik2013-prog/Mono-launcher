package com.example.core.pojav

import android.app.Activity
import android.content.Context
import android.view.Surface
import com.example.core.database.AccountEntity
import com.example.core.database.InstanceEntity
import com.example.core.model.GcAlgorithm
import com.example.core.model.GraphicsRenderer
import com.example.core.model.JreRuntime
import java.io.File
import java.lang.reflect.Method

/**
 * Состояние привязки к нативному ядру PojavLauncher
 * (net.kdt.pojavlaunch.utils.JREUtils, org.lwjgl.glfw.CallbackBridge, net.kdt.pojavlaunch.Tools).
 */
data class PojavCoreStatus(
    val hasJreUtils: Boolean,
    val hasCallbackBridge: Boolean,
    val hasTools: Boolean,
    val hasLibPojavExec: Boolean,
    val hasLibGl4es: Boolean
) {
    val isReadyForRealLaunch: Boolean
        get() = hasJreUtils && hasCallbackBridge && hasLibPojavExec

    val summary: String
        get() = when {
            isReadyForRealLaunch -> "Ядро PojavLauncher подключено (libpojavexec.so + CallbackBridge + JREUtils)"
            hasJreUtils || hasCallbackBridge -> "Найдены Java-классы Pojav, отсутствует libpojavexec.so"
            else -> "Ядро PojavLauncher не подключено в текущей сборке (подключите :app_pojavlauncher / jniLibs)"
        }
}

/**
 * Параметры запуска Minecraft: Java Edition, передаваемые напрямую в JREUtils PojavLauncher.
 */
data class PojavLaunchSpec(
    val instance: InstanceEntity,
    val account: AccountEntity?,
    val gameDir: File,
    val versionsDir: File,
    val assetsDir: File,
    val librariesDir: File,
    val jreHome: File,
    val mainClass: String,
    val classPath: String,
    val jvmArgs: List<String>,
    val gameArgs: List<String>,
    val envVars: Map<String, String>
)

/**
 * Тонкий Kotlin-адаптер поверх оригинальных классов PojavLauncher:
 * - `net.kdt.pojavlaunch.utils.JREUtils`
 * - `org.lwjgl.glfw.CallbackBridge`
 * - `net.kdt.pojavlaunch.Tools`
 *
 * НЕ содержит самодельного JVM-запуска или рендера: при наличии скомпилированного
 * ядра PojavLauncher вызывает его методы напрямую без переписывания C++/JNI слоя.
 */
object PojavCoreBridge {

    private const val CLASS_JRE_UTILS = "net.kdt.pojavlaunch.utils.JREUtils"
    private const val CLASS_CALLBACK_BRIDGE = "org.lwjgl.glfw.CallbackBridge"
    private const val CLASS_TOOLS = "net.kdt.pojavlaunch.Tools"

    private val jreUtilsClass: Class<*>? by lazy { loadClassOrNull(CLASS_JRE_UTILS) }
    private val callbackBridgeClass: Class<*>? by lazy { loadClassOrNull(CLASS_CALLBACK_BRIDGE) }
    private val toolsClass: Class<*>? by lazy { loadClassOrNull(CLASS_TOOLS) }

    @Volatile
    private var libPojavLoaded: Boolean = false

    @Volatile
    private var libGl4esPresent: Boolean = false

    fun inspectCore(context: Context): PojavCoreStatus {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val hasPojavSo = File(nativeDir, "libpojavexec.so").exists() || libPojavLoaded
        val hasGl4esSo = File(nativeDir, "libgl4es_114.so").exists() ||
            File(nativeDir, "libgl4es_115.so").exists() || libGl4esPresent
        libGl4esPresent = hasGl4esSo
        return PojavCoreStatus(
            hasJreUtils = jreUtilsClass != null,
            hasCallbackBridge = callbackBridgeClass != null,
            hasTools = toolsClass != null,
            hasLibPojavExec = hasPojavSo,
            hasLibGl4es = hasGl4esSo
        )
    }

    fun tryLoadNativeLibs(): Boolean {
        if (libPojavLoaded) return true
        return runCatching {
            System.loadLibrary("pojavexec")
            libPojavLoaded = true
            true
        }.getOrDefault(false)
    }

    // ---- Построение реального окружения и аргументов для JREUtils ----
    fun buildLaunchSpec(
        context: Context,
        instance: InstanceEntity,
        account: AccountEntity?,
        accessToken: String?,
        mainClass: String,
        rootDir: File
    ): PojavLaunchSpec {
        val gameDir = File(rootDir, "instances/${instance.gameDirName}").apply { mkdirs() }
        val versionsDir = File(rootDir, "versions").apply { mkdirs() }
        val assetsDir = File(rootDir, "assets").apply { mkdirs() }
        val librariesDir = File(rootDir, "libraries").apply { mkdirs() }
        val jreEnum = runCatching { JreRuntime.valueOf(instance.jreVersion) }.getOrDefault(JreRuntime.JRE_21)
        val gcEnum = runCatching { GcAlgorithm.valueOf(instance.gcType) }.getOrDefault(GcAlgorithm.G1GC)
        val rendererEnum = runCatching { GraphicsRenderer.valueOf(instance.renderer) }.getOrDefault(GraphicsRenderer.GL4ES)
        val jreHome = File(rootDir, "runtimes/${jreEnum.dirName}")

        val env = linkedMapOf<String, String>()
        env["JAVA_HOME"] = jreHome.absolutePath
        env["HOME"] = gameDir.absolutePath
        env["TMPDIR"] = File(gameDir, "tmp").apply { mkdirs() }.absolutePath
        env["POJAV_RENDERER"] = when (rendererEnum) {
            GraphicsRenderer.GL4ES -> "opengles2"
            GraphicsRenderer.ZINK -> "vulkan_zink"
            GraphicsRenderer.ANGLE -> "opengles3_desktopgl_angle_vulkan"
            GraphicsRenderer.VIRGL -> "virgl"
        }
        when (rendererEnum) {
            GraphicsRenderer.GL4ES -> {
                env["LIBGL_ES"] = "2"
                env["LIBGL_MIPMAP"] = "3"
                env["LIBGL_NORMALIZE"] = "1"
                env["LIBGL_NOERROR"] = "1"
            }
            GraphicsRenderer.ZINK -> {
                env["GALLIUM_DRIVER"] = "zink"
                env["MESA_GL_VERSION_OVERRIDE"] = "4.6"
                env["MESA_GLSL_VERSION_OVERRIDE"] = "460"
                env["LIBGL_DRI3_DISABLE"] = "1"
            }
            GraphicsRenderer.ANGLE -> {
                env["ANGLE_DEFAULT_PLATFORM"] = "vulkan"
                env["LIBGL_ES"] = "3"
            }
            GraphicsRenderer.VIRGL -> {
                env["GALLIUM_DRIVER"] = "virpipe"
            }
        }

        val minRam = (instance.ramMb / 2).coerceAtLeast(512)
        val clientJar = "${versionsDir.absolutePath}/${instance.mcVersion}/${instance.mcVersion}.jar"
        val jvmArgs = buildList {
            add("-Xms${minRam}M")
            add("-Xmx${instance.ramMb}M")
            add(gcEnum.flag)
            add("-XX:+UnlockExperimentalVMOptions")
            add("-XX:+DisableExplicitGC")
            add("-Duser.home=${gameDir.absolutePath}")
            add("-Djava.io.tmpdir=${File(gameDir, "tmp").absolutePath}")
            add("-Dorg.lwjgl.opengl.libname=${rendererEnum.libraryName}")
            add("-Dminecraft.launcher.brand=MonolithPojav")
            add("-Dminecraft.launcher.version=2.0.0")
            if (account?.accountType == "ELYBY" && account.authServerUrl.isNotBlank()) {
                val agentJar = File(rootDir, "authlib-injector.jar").absolutePath
                add("-javaagent:$agentJar=${account.authServerUrl}")
            }
            instance.customJvmArgs.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.forEach(::add)
            add("-Djava.class.path=$clientJar")
        }

        val gameArgs = listOf(
            "--username", account?.username ?: "Player",
            "--version", instance.mcVersion,
            "--gameDir", gameDir.absolutePath,
            "--assetsDir", assetsDir.absolutePath,
            "--assetIndex", instance.mcVersion,
            "--uuid", account?.uuid ?: "00000000-0000-0000-0000-000000000000",
            "--accessToken", accessToken ?: "0",
            "--userType", if (account?.accountType == "MICROSOFT") "msa" else "legacy",
            "--versionType", "Monolith"
        )

        return PojavLaunchSpec(
            instance = instance,
            account = account,
            gameDir = gameDir,
            versionsDir = versionsDir,
            assetsDir = assetsDir,
            librariesDir = librariesDir,
            jreHome = jreHome,
            mainClass = mainClass,
            classPath = clientJar,
            jvmArgs = jvmArgs,
            gameArgs = gameArgs,
            envVars = env
        )
    }

    // ---- Прямые вызовы PojavLauncher JREUtils ----
    fun setupBridgeWindow(surface: Surface): Boolean {
        return invokeStatic(
            clazz = jreUtilsClass,
            methodName = "setupBridgeWindow",
            paramTypes = arrayOf(Any::class.java),
            args = arrayOf(surface)
        ) || invokeStatic(
            clazz = jreUtilsClass,
            methodName = "setupBridgeWindow",
            paramTypes = arrayOf(Surface::class.java),
            args = arrayOf(surface)
        )
    }

    fun releaseBridgeWindow(): Boolean {
        return invokeStatic(
            clazz = jreUtilsClass,
            methodName = "releaseBridgeWindow",
            paramTypes = emptyArray(),
            args = emptyArray()
        )
    }

    fun setLdLibraryPath(libPath: String): Boolean {
        return invokeStatic(
            clazz = jreUtilsClass,
            methodName = "setLdLibraryPath",
            paramTypes = arrayOf(String::class.java),
            args = arrayOf(libPath)
        )
    }

    fun setCustomEnvironment(env: Map<String, String>) {
        val setter = findStatic(jreUtilsClass, "setenv", String::class.java, String::class.java)
            ?: findStatic(jreUtilsClass, "setCustomEnv", Map::class.java)
        if (setter != null) {
            runCatching {
                if (setter.parameterCount == 2) {
                    env.forEach { (k, v) -> setter.invoke(null, k, v) }
                } else {
                    setter.invoke(null, env)
                }
            }
        }
    }

    /**
     * Запускает настоящий Minecraft: Java Edition через JREUtils.launchJavaVM(activity, runtime, gameDir, jvmArgs, userArgs).
     */
    fun launchJavaVM(
        activity: Activity,
        spec: PojavLaunchSpec,
        onLog: (String) -> Unit
    ): Result<Unit> = runCatching {
        tryLoadNativeLibs()
        val status = inspectCore(activity)
        if (!status.isReadyForRealLaunch) {
            onLog("[POJAV] ${status.summary}")
            onLog("[POJAV] Ожидаемые классы: $CLASS_JRE_UTILS, $CLASS_CALLBACK_BRIDGE, $CLASS_TOOLS")
            spec.envVars.forEach { (k, v) -> onLog("[ENV] $k=$v") }
            onLog("[JVM] ${spec.jvmArgs.joinToString(" ")}")
            onLog("[MAIN] ${spec.mainClass} ${spec.gameArgs.joinToString(" ")}")
            error(status.summary)
        }

        setCustomEnvironment(spec.envVars)
        val ldPath = "${spec.jreHome.absolutePath}/lib/jli:${spec.jreHome.absolutePath}/lib/server:${activity.applicationInfo.nativeLibraryDir}"
        setLdLibraryPath(ldPath)

        // Совместимость со всеми актуальными сигнатурами JREUtils.launchJavaVM в PojavLauncher
        val launchMethod = jreUtilsClass?.methods?.firstOrNull { method ->
            method.name == "launchJavaVM" && method.parameterCount >= 4
        } ?: error("Метод JREUtils.launchJavaVM(...) не найден в подключённом ядре")

        val allArgs = buildList {
            addAll(spec.jvmArgs)
            add(spec.mainClass)
            addAll(spec.gameArgs)
        }

        onLog("[POJAV] Передача управления в ${launchMethod.name} (${spec.instance.mcVersion})")
        when (launchMethod.parameterCount) {
            5 -> launchMethod.invoke(null, activity, null, spec.gameDir, spec.jvmArgs, spec.mainClass)
            4 -> launchMethod.invoke(null, activity, spec.jvmArgs, allArgs, spec.mainClass)
            else -> launchMethod.invoke(null, activity, spec.gameDir, allArgs)
        }
    }

    // ---- Прямые вызовы PojavLauncher CallbackBridge (ввод LWJGL/GLFW) ----
    fun setInputReady(ready: Boolean) {
        invokeStatic(callbackBridgeClass, "nativeSetInputReady", arrayOf(Boolean::class.javaPrimitiveType!!), arrayOf(ready))
    }

    fun sendUpdateWindowSize(width: Int, height: Int) {
        invokeStatic(
            callbackBridgeClass,
            "sendUpdateWindowSize",
            arrayOf(Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!),
            arrayOf(width, height)
        )
    }

    fun sendKeyPress(lwjglKeyCode: Int, keyChar: Char = '\u0000', isDown: Boolean, modifiers: Int = 0) {
        val sent = invokeStatic(
            callbackBridgeClass,
            "sendKeyPress",
            arrayOf(
                Int::class.javaPrimitiveType!!,
                Char::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            ),
            arrayOf(lwjglKeyCode, keyChar, 0, modifiers, isDown)
        )
        if (!sent) {
            // Запасная сигнатура PojavLauncher: sendKeyPress(int keycode, int modifiers, boolean status)
            invokeStatic(
                callbackBridgeClass,
                "sendKeyPress",
                arrayOf(
                    Int::class.javaPrimitiveType!!,
                    Int::class.javaPrimitiveType!!,
                    Boolean::class.javaPrimitiveType!!
                ),
                arrayOf(lwjglKeyCode, modifiers, isDown)
            )
        }
    }

    fun sendCursorPos(x: Float, y: Float) {
        invokeStatic(
            callbackBridgeClass,
            "sendCursorPos",
            arrayOf(Float::class.javaPrimitiveType!!, Float::class.javaPrimitiveType!!),
            arrayOf(x, y)
        )
    }

    fun sendMouseButton(button: Int, isDown: Boolean) {
        invokeStatic(
            callbackBridgeClass,
            "sendMouseButton",
            arrayOf(Int::class.javaPrimitiveType!!, Boolean::class.javaPrimitiveType!!),
            arrayOf(button, isDown)
        )
    }

    fun sendScroll(xOffset: Double, yOffset: Double) {
        invokeStatic(
            callbackBridgeClass,
            "sendScroll",
            arrayOf(Double::class.javaPrimitiveType!!, Double::class.javaPrimitiveType!!),
            arrayOf(xOffset, yOffset)
        )
    }

    // ---- Вспомогательные методы рефлексии ----
    private fun loadClassOrNull(name: String): Class<*>? = runCatching { Class.forName(name) }.getOrNull()

    private fun findStatic(clazz: Class<*>?, name: String, vararg types: Class<*>): Method? {
        return runCatching { clazz?.getMethod(name, *types) }.getOrNull()
    }

    private fun invokeStatic(
        clazz: Class<*>?,
        methodName: String,
        paramTypes: Array<Class<*>>,
        args: Array<Any>
    ): Boolean {
        val method = findStatic(clazz, methodName, *paramTypes) ?: return false
        return runCatching {
            method.invoke(null, *args)
            true
        }.getOrDefault(false)
    }
}
