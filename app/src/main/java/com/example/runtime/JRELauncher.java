package com.example.runtime;

import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Java-мост между Kotlin UI-слоем Monolith Launcher и нативным C++ JNI-слоем libmonolith_bridge.so.
 * Отвечает за настройку переменных среды (GL4ES/Zink/ANGLE/VirGL), запуск OpenJDK в отдельном потоке,
 * передачу ANativeWindow и проброс клавиатуры/мыши в LWJGL/GLFW.
 */
public final class JRELauncher {

    public interface LogListener {
        void onLogLine(@NonNull String line);
    }

    private static volatile boolean sNativeLoaded = false;

    static {
        try {
            System.loadLibrary("monolith_bridge");
            sNativeLoaded = true;
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    private JRELauncher() {}

    public static boolean isNativeBridgeLoaded() {
        return sNativeLoaded;
    }

    public static Map<String, String> buildEnvironment(
            @NonNull File javaHome,
            @NonNull File nativeLibDir,
            @NonNull String rendererKey,
            @NonNull File gameDir,
            @NonNull String authServerUrl
    ) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("JAVA_HOME", javaHome.getAbsolutePath());
        env.put("HOME", gameDir.getAbsolutePath());
        env.put("TMPDIR", new File(gameDir, "tmp").getAbsolutePath());
        env.put("LD_LIBRARY_PATH", javaHome.getAbsolutePath() + "/lib/jli:" +
                javaHome.getAbsolutePath() + "/lib/server:" + nativeLibDir.getAbsolutePath());

        switch (rendererKey) {
            case "ZINK":
                env.put("MONOLITH_RENDERER", "vulkan_zink");
                env.put("GALLIUM_DRIVER", "zink");
                env.put("MESA_GL_VERSION_OVERRIDE", "4.6");
                env.put("MESA_GLSL_VERSION_OVERRIDE", "460");
                env.put("LIBGL_DRI3_DISABLE", "1");
                break;
            case "ANGLE":
                env.put("MONOLITH_RENDERER", "opengles3_angle");
                env.put("ANGLE_DEFAULT_PLATFORM", "vulkan");
                env.put("LIBGL_ES", "3");
                break;
            case "VIRGL":
                env.put("MONOLITH_RENDERER", "virgl");
                env.put("GALLIUM_DRIVER", "virpipe");
                env.put("VTEST_SOCKET_NAME", gameDir.getAbsolutePath() + "/.virgl_test");
                break;
            case "GL4ES":
            default:
                env.put("MONOLITH_RENDERER", "opengles2_gl4es");
                env.put("LIBGL_ES", "2");
                env.put("LIBGL_MIPMAP", "3");
                env.put("LIBGL_NORMALIZE", "1");
                env.put("LIBGL_NOERROR", "1");
                break;
        }

        if (!authServerUrl.isEmpty()) {
            env.put("AUTHLIB_INJECTOR_URL", authServerUrl);
        }
        return env;
    }

    public static List<String> buildJvmArgs(
            int ramMb,
            @NonNull String gcFlag,
            @NonNull String customArgs,
            @NonNull String classPath,
            @NonNull File gameDir,
            @Nullable String authlibInjectorPath,
            @Nullable String authServerUrl
    ) {
        List<String> args = new ArrayList<>();
        int minRam = Math.max(512, ramMb / 2);
        args.add("-Xms" + minRam + "M");
        args.add("-Xmx" + ramMb + "M");
        args.add(gcFlag);
        args.add("-XX:+UnlockExperimentalVMOptions");
        args.add("-XX:+DisableExplicitGC");
        args.add("-Dorg.lwjgl.opengl.libname=libgl4es_114.so");
        args.add("-Duser.home=" + gameDir.getAbsolutePath());
        args.add("-Djava.io.tmpdir=" + new File(gameDir, "tmp").getAbsolutePath());
        args.add("-Djava.awt.headless=false");
        args.add("-Dminecraft.launcher.brand=MonolithLauncher");
        args.add("-Dminecraft.launcher.version=1.0.0");

        if (authlibInjectorPath != null && authServerUrl != null && !authServerUrl.isEmpty()) {
            args.add("-javaagent:" + authlibInjectorPath + "=" + authServerUrl);
        }

        String trimmed = customArgs.trim();
        if (!trimmed.isEmpty()) {
            for (String token : trimmed.split("\\s+")) {
                if (!token.isEmpty()) args.add(token);
            }
        }

        args.add("-Djava.class.path=" + classPath);
        return args;
    }

    public static int launchSafely(
            @NonNull File javaHome,
            @NonNull File nativeLibDir,
            @NonNull File gameDir,
            @NonNull String rendererKey,
            @NonNull String mainClass,
            @NonNull List<String> jvmArgs,
            @NonNull List<String> gameArgs,
            @NonNull LogListener listener
    ) {
        Map<String, String> env = buildEnvironment(javaHome, nativeLibDir, rendererKey, gameDir, "");
        if (!sNativeLoaded) {
            listener.onLogLine("[RUNTIME] Нативная библиотека libmonolith_bridge.so не собрана в этой среде (нет NDK).");
            for (Map.Entry<String, String> e : env.entrySet()) {
                listener.onLogLine("[ENV] " + e.getKey() + "=" + e.getValue());
            }
            for (String arg : jvmArgs) {
                listener.onLogLine("[JVM] " + arg);
            }
            listener.onLogLine("[MAIN] " + mainClass + " " + String.join(" ", gameArgs));
            return -100;
        }

        nativeAttachLogListener(listener);
        for (Map.Entry<String, String> e : env.entrySet()) {
            nativeSetEnv(e.getKey(), e.getValue());
        }
        String libJvmPath = new File(javaHome, "lib/server/libjvm.so").getAbsolutePath();
        return nativeLaunchJVM(
                libJvmPath,
                jvmArgs.toArray(new String[0]),
                mainClass,
                gameArgs.toArray(new String[0])
        );
    }

    public static void attachSurfaceSafely(@Nullable Surface surface, int width, int height) {
        if (sNativeLoaded) {
            nativeSetSurface(surface, width, height);
        }
    }

    public static void sendKeySafely(int lwjglKeyCode, boolean pressed) {
        if (sNativeLoaded) {
            nativeSendKeyEvent(lwjglKeyCode, 0, pressed, 0);
        }
    }

    public static void sendMouseButtonSafely(int button, boolean pressed) {
        if (sNativeLoaded) {
            nativeSendMouseButton(button, pressed, 0);
        }
    }

    public static void sendCursorDeltaSafely(double x, double y) {
        if (sNativeLoaded) {
            nativeSendCursorPos(x, y);
        }
    }

    // Native JNI declarations (реализация в app/src/main/cpp/native-lib.cpp)
    private static native void nativeSetEnv(String key, String value);
    private static native void nativeAttachLogListener(LogListener listener);
    private static native void nativeSetSurface(Surface surface, int width, int height);
    private static native long nativeGetWindowHandle();
    private static native int nativeLaunchJVM(String libJvmPath, String[] jvmArgs, String mainClass, String[] gameArgs);
    private static native void nativeSendKeyEvent(int lwjglKeyCode, int scancode, boolean pressed, int mods);
    private static native void nativeSendCursorPos(double x, double y);
    private static native void nativeSendMouseButton(int button, boolean pressed, int mods);
    private static native void nativeSendScroll(double xOff, double yOff);
}
