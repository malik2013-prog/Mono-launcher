#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#include <atomic>
#include <cstdlib>
#include <cstring>
#include <dlfcn.h>
#include <mutex>
#include <pthread.h>
#include <sstream>
#include <string>
#include <unistd.h>
#include <vector>

#define LOG_TAG "MonolithJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Прототипы Invocation API OpenJDK (загружаются динамически из libjvm.so через dlopen)
typedef jint (*JNI_CreateJavaVM_fn)(JavaVM **pvm, void **penv, void *args);

namespace {
    std::mutex g_window_mutex;
    ANativeWindow *g_native_window = nullptr;
    std::atomic<int> g_window_width{1280};
    std::atomic<int> g_window_height{720};

    JavaVM *g_android_vm = nullptr;
    jobject g_log_listener = nullptr;
    jmethodID g_on_log_method = nullptr;

    std::atomic<bool> g_logger_running{false};
    int g_pipe_fds[2] = {-1, -1};
    pthread_t g_logger_thread{};

    // Ссылка на колбэки GLFW/LWJGL внутри запущенной OpenJDK VM
    std::mutex g_input_mutex;
    JavaVM *g_target_jvm = nullptr;
    jclass g_glfw_bridge_class = nullptr;
    jmethodID g_key_cb = nullptr;
    jmethodID g_cursor_cb = nullptr;
    jmethodID g_mouse_btn_cb = nullptr;
    jmethodID g_scroll_cb = nullptr;

    void emit_log_to_java(const char *line) {
        if (!g_android_vm || !g_log_listener || !g_on_log_method || !line) return;
        JNIEnv *env = nullptr;
        bool attached = false;
        if (g_android_vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
            if (g_android_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
            attached = true;
        }
        jstring jline = env->NewStringUTF(line);
        if (jline) {
            env->CallVoidMethod(g_log_listener, g_on_log_method, jline);
            env->DeleteLocalRef(jline);
        }
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (attached) g_android_vm->DetachCurrentThread();
    }

    void *stdout_redirect_worker(void *) {
        char buffer[1024];
        while (g_logger_running.load()) {
            ssize_t count = read(g_pipe_fds[0], buffer, sizeof(buffer) - 1);
            if (count <= 0) break;
            buffer[count] = '\0';
            __android_log_print(ANDROID_LOG_INFO, "MinecraftStdout", "%s", buffer);
            emit_log_to_java(buffer);
        }
        return nullptr;
    }

    void start_stdio_redirect() {
        if (g_logger_running.exchange(true)) return;
        if (pipe(g_pipe_fds) != 0) {
            LOGE("Не удалось создать pipe для stdout/stderr");
            g_logger_running.store(false);
            return;
        }
        setvbuf(stdout, nullptr, _IOLBF, 0);
        setvbuf(stderr, nullptr, _IONBF, 0);
        dup2(g_pipe_fds[1], STDOUT_FILENO);
        dup2(g_pipe_fds[1], STDERR_FILENO);
        pthread_create(&g_logger_thread, nullptr, stdout_redirect_worker, nullptr);
    }

    struct JvmLaunchParams {
        std::string libjvm_path;
        std::vector<std::string> jvm_args;
        std::string main_class;
        std::vector<std::string> game_args;
    };

    void *jvm_launcher_thread(void *raw_params) {
        std::unique_ptr<JvmLaunchParams> params(static_cast<JvmLaunchParams *>(raw_params));

        void *jvm_handle = dlopen(params->libjvm_path.c_str(), RTLD_LAZY | RTLD_GLOBAL);
        if (!jvm_handle) {
            std::string err = std::string("[JNI-ERR] dlopen libjvm.so: ") + dlerror();
            LOGE("%s", err.c_str());
            emit_log_to_java(err.c_str());
            return nullptr;
        }

        auto create_vm = reinterpret_cast<JNI_CreateJavaVM_fn>(
            dlsym(jvm_handle, "JNI_CreateJavaVM")
        );
        if (!create_vm) {
            emit_log_to_java("[JNI-ERR] Символ JNI_CreateJavaVM не найден в libjvm.so");
            return nullptr;
        }

        std::vector<JavaVMOption> options;
        options.reserve(params->jvm_args.size());
        for (const auto &arg : params->jvm_args) {
            JavaVMOption opt{};
            opt.optionString = const_cast<char *>(arg.c_str());
            opt.extraInfo = nullptr;
            options.push_back(opt);
        }

        JavaVMInitArgs init_args{};
        init_args.version = JNI_VERSION_1_8;
        init_args.nOptions = static_cast<jint>(options.size());
        init_args.options = options.data();
        init_args.ignoreUnrecognized = JNI_TRUE;

        JavaVM *jvm = nullptr;
        JNIEnv *env = nullptr;
        jint status = create_vm(&jvm, reinterpret_cast<void **>(&env), &init_args);
        if (status != JNI_OK || !jvm || !env) {
            std::ostringstream oss;
            oss << "[JNI-ERR] JNI_CreateJavaVM завершился с кодом " << status;
            emit_log_to_java(oss.str().c_str());
            return nullptr;
        }

        {
            std::lock_guard<std::mutex> lock(g_input_mutex);
            g_target_jvm = jvm;
            // При наличии org/lwjgl/glfw/CallbackBridge сохраняем методы для ввода
            jclass bridge = env->FindClass("org/lwjgl/glfw/CallbackBridge");
            if (bridge && !env->ExceptionCheck()) {
                g_glfw_bridge_class = static_cast<jclass>(env->NewGlobalRef(bridge));
                g_key_cb = env->GetStaticMethodID(g_glfw_bridge_class, "receiveKey", "(IIZI)V");
                g_cursor_cb = env->GetStaticMethodID(g_glfw_bridge_class, "receiveCursorPos", "(DD)V");
                g_mouse_btn_cb = env->GetStaticMethodID(g_glfw_bridge_class, "receiveMouseButton", "(IZI)V");
                g_scroll_cb = env->GetStaticMethodID(g_glfw_bridge_class, "receiveScroll", "(DD)V");
            } else {
                env->ExceptionClear();
            }
        }

        // Поиск mainClass (например: net/minecraft/client/main/Main)
        std::string internal_main = params->main_class;
        for (char &ch : internal_main) {
            if (ch == '.') ch = '/';
        }

        jclass main_cls = env->FindClass(internal_main.c_str());
        if (!main_cls) {
            std::string msg = "[JNI-ERR] Не найден mainClass: " + internal_main;
            emit_log_to_java(msg.c_str());
            env->ExceptionDescribe();
            return nullptr;
        }

        jmethodID main_method = env->GetStaticMethodID(main_cls, "main", "([Ljava/lang/String;)V");
        if (!main_method) {
            emit_log_to_java("[JNI-ERR] Метод main(String[]) не найден");
            return nullptr;
        }

        jclass string_cls = env->FindClass("java/lang/String");
        jobjectArray mc_args = env->NewObjectArray(
            static_cast<jsize>(params->game_args.size()), string_cls, nullptr
        );
        for (jsize i = 0; i < static_cast<jsize>(params->game_args.size()); ++i) {
            jstring s = env->NewStringUTF(params->game_args[i].c_str());
            env->SetObjectArrayElement(mc_args, i, s);
            env->DeleteLocalRef(s);
        }

        emit_log_to_java("[JNI] Вызов net.minecraft.client.main.Main...");
        env->CallStaticVoidMethod(main_cls, main_method, mc_args);

        if (env->ExceptionCheck()) {
            env->ExceptionDescribe();
            emit_log_to_java("[JNI-ERR] Исключение в основном потоке Minecraft");
        }

        jvm->DestroyJavaVM();
        return nullptr;
    }
}

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    g_android_vm = vm;
    LOGI("Monolith JNI bridge загружен");
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSetEnv(
    JNIEnv *env, jclass, jstring key, jstring value
) {
    const char *k = env->GetStringUTFChars(key, nullptr);
    const char *v = env->GetStringUTFChars(value, nullptr);
    if (k && v) {
        setenv(k, v, 1);
        LOGI("setenv(%s=%s)", k, v);
    }
    if (k) env->ReleaseStringUTFChars(key, k);
    if (v) env->ReleaseStringUTFChars(value, v);
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeAttachLogListener(
    JNIEnv *env, jclass, jobject listener
) {
    if (g_log_listener) {
        env->DeleteGlobalRef(g_log_listener);
        g_log_listener = nullptr;
    }
    if (!listener) return;
    g_log_listener = env->NewGlobalRef(listener);
    jclass cls = env->GetObjectClass(listener);
    g_on_log_method = env->GetMethodID(cls, "onLogLine", "(Ljava/lang/String;)V");
    start_stdio_redirect();
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSetSurface(
    JNIEnv *env, jclass, jobject surface, jint width, jint height
) {
    std::lock_guard<std::mutex> lock(g_window_mutex);
    if (g_native_window) {
        ANativeWindow_release(g_native_window);
        g_native_window = nullptr;
    }
    if (surface) {
        g_native_window = ANativeWindow_fromSurface(env, surface);
        if (g_native_window) {
            g_window_width.store(width);
            g_window_height.store(height);
            ANativeWindow_setBuffersGeometry(g_native_window, width, height, WINDOW_FORMAT_RGBA_8888);
            LOGI("ANativeWindow подключён: %dx%d", width, height);
        }
    }
}

JNIEXPORT jlong JNICALL
Java_com_example_runtime_JRELauncher_nativeGetWindowHandle(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_window_mutex);
    return reinterpret_cast<jlong>(g_native_window);
}

JNIEXPORT jint JNICALL
Java_com_example_runtime_JRELauncher_nativeLaunchJVM(
    JNIEnv *env,
    jclass,
    jstring jLibJvmPath,
    jobjectArray jJvmArgs,
    jstring jMainClass,
    jobjectArray jGameArgs
) {
    auto *params = new JvmLaunchParams();
    const char *lib_path = env->GetStringUTFChars(jLibJvmPath, nullptr);
    params->libjvm_path = lib_path ? lib_path : "";
    if (lib_path) env->ReleaseStringUTFChars(jLibJvmPath, lib_path);

    const char *main_cls = env->GetStringUTFChars(jMainClass, nullptr);
    params->main_class = main_cls ? main_cls : "net.minecraft.client.main.Main";
    if (main_cls) env->ReleaseStringUTFChars(jMainClass, main_cls);

    jsize jvm_count = env->GetArrayLength(jJvmArgs);
    for (jsize i = 0; i < jvm_count; ++i) {
        auto s = static_cast<jstring>(env->GetObjectArrayElement(jJvmArgs, i));
        const char *c = env->GetStringUTFChars(s, nullptr);
        if (c) params->jvm_args.emplace_back(c);
        if (c) env->ReleaseStringUTFChars(s, c);
        env->DeleteLocalRef(s);
    }

    jsize game_count = env->GetArrayLength(jGameArgs);
    for (jsize i = 0; i < game_count; ++i) {
        auto s = static_cast<jstring>(env->GetObjectArrayElement(jGameArgs, i));
        const char *c = env->GetStringUTFChars(s, nullptr);
        if (c) params->game_args.emplace_back(c);
        if (c) env->ReleaseStringUTFChars(s, c);
        env->DeleteLocalRef(s);
    }

    pthread_attr_t attr;
    pthread_attr_init(&attr);
    // Minecraft + модлоадеры требуют увеличенный стек (16 МБ)
    pthread_attr_setstacksize(&attr, 16 * 1024 * 1024);

    pthread_t thread{};
    int rc = pthread_create(&thread, &attr, jvm_launcher_thread, params);
    pthread_attr_destroy(&attr);
    if (rc != 0) {
        delete params;
        LOGE("Ошибка pthread_create: %d", rc);
        return rc;
    }
    pthread_detach(thread);
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSendKeyEvent(
    JNIEnv *, jclass, jint lwjglKeyCode, jint scancode, jboolean pressed, jint mods
) {
    std::lock_guard<std::mutex> lock(g_input_mutex);
    if (!g_target_jvm || !g_glfw_bridge_class || !g_key_cb) return;
    JNIEnv *env = nullptr;
    if (g_target_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) return;
    env->CallStaticVoidMethod(g_glfw_bridge_class, g_key_cb, lwjglKeyCode, scancode, pressed, mods);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSendCursorPos(JNIEnv *, jclass, jdouble x, jdouble y) {
    std::lock_guard<std::mutex> lock(g_input_mutex);
    if (!g_target_jvm || !g_glfw_bridge_class || !g_cursor_cb) return;
    JNIEnv *env = nullptr;
    if (g_target_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) return;
    env->CallStaticVoidMethod(g_glfw_bridge_class, g_cursor_cb, x, y);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSendMouseButton(
    JNIEnv *, jclass, jint button, jboolean pressed, jint mods
) {
    std::lock_guard<std::mutex> lock(g_input_mutex);
    if (!g_target_jvm || !g_glfw_bridge_class || !g_mouse_btn_cb) return;
    JNIEnv *env = nullptr;
    if (g_target_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) return;
    env->CallStaticVoidMethod(g_glfw_bridge_class, g_mouse_btn_cb, button, pressed, mods);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

JNIEXPORT void JNICALL
Java_com_example_runtime_JRELauncher_nativeSendScroll(JNIEnv *, jclass, jdouble xOff, jdouble yOff) {
    std::lock_guard<std::mutex> lock(g_input_mutex);
    if (!g_target_jvm || !g_glfw_bridge_class || !g_scroll_cb) return;
    JNIEnv *env = nullptr;
    if (g_target_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK || !env) return;
    env->CallStaticVoidMethod(g_glfw_bridge_class, g_scroll_cb, xOff, yOff);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

} // extern "C"
