#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <string>
#include <vector>
#include <unistd.h>
#include <pthread.h>
#include <fcntl.h>
#include <signal.h>
#include <sys/resource.h>
#include <unwind.h>

#define LOG_TAG "AetherJNI"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static ANativeWindow* g_window = nullptr;
static jobject g_surface_global = nullptr;
static int g_window_width = 1280;
static int g_window_height = 720;
static double g_cursor_x = 640.0;
static double g_cursor_y = 360.0;
static JavaVM* g_jvm = nullptr;
static jobject g_callback_obj = nullptr;
static jmethodID g_on_native_log_method = nullptr;
static bool g_stdio_redirected = false;
static int g_pipe_fd[2] = {-1, -1};
static FILE* g_persistent_log_fp = nullptr;
static volatile int g_exit_hint = 0; // 1 = JVM gagal dibuat (launcher Java akan memanggil exit(1))
static pthread_mutex_t g_log_mutex = PTHREAD_MUTEX_INITIALIZER;

typedef int (*JLI_Launch_func)(
    int argc, char ** argv,
    int jargc, const char** jargv,
    int appclassc, const char** appclassv,
    const char* fullversion,
    const char* dotversion,
    const char* pname,
    const char* lname,
    jboolean javaargs,
    jboolean cpwildcard,
    jboolean javaw,
    jint ergo
);

// Legacy Boat / Pojav GLFW symbols
typedef void (*glfw_set_window_ptr_t)(ANativeWindow* win, int w, int h);
typedef void (*glfw_cursor_pos_t)(double x, double y);
typedef void (*glfw_mouse_btn_t)(int button, int action, int mods);
typedef void (*glfw_key_event_t)(int key, int scancode, int action, int mods);

// Modern MojoLauncher / DNBootstrap GLFW JNI symbols
typedef jboolean (*dnb_glfw_init_t)(JNIEnv* env, jclass clazz);
typedef void (*dnb_surface_created_t)(JNIEnv* env, jclass clazz, jobject surface);
typedef void (*dnb_surface_updated_t)(JNIEnv* env, jclass clazz);
typedef void (*dnb_surface_destroyed_t)(JNIEnv* env, jclass clazz);
typedef void (*dnb_mouse_pos_t)(JNIEnv* env, jclass clazz, jdouble x, jdouble y);
typedef void (*dnb_mouse_btn_t)(JNIEnv* env, jclass clazz, jint button, jint action, jint mods);
typedef void (*dnb_key_event_t)(JNIEnv* env, jclass clazz, jint key, jint scancode, jint action, jint mods);

static glfw_set_window_ptr_t p_set_window = nullptr;
static glfw_cursor_pos_t p_cursor_pos = nullptr;
static glfw_mouse_btn_t p_mouse_btn = nullptr;
static glfw_key_event_t p_key_event = nullptr;

static dnb_glfw_init_t p_dnb_init = nullptr;
static dnb_surface_created_t p_dnb_surface_created = nullptr;
static dnb_surface_updated_t p_dnb_surface_updated = nullptr;
static dnb_surface_destroyed_t p_dnb_surface_destroyed = nullptr;
static dnb_mouse_pos_t p_dnb_mouse_pos = nullptr;
static dnb_mouse_btn_t p_dnb_mouse_btn = nullptr;
static dnb_key_event_t p_dnb_key_event = nullptr;
static jclass g_dnb_glfw_class = nullptr;
static bool g_dnb_initialized = false;

static void writePersistentLog(const char* msg) {
    if (msg && strstr(msg, "Could not create the Java Virtual Machine")) g_exit_hint = 1;
    pthread_mutex_lock(&g_log_mutex);
    if (g_persistent_log_fp) {
        fprintf(g_persistent_log_fp, "%s\n", msg);
        fflush(g_persistent_log_fp);
    }
    pthread_mutex_unlock(&g_log_mutex);
}

struct BacktraceState {
    void** current;
    void** end;
};

static _Unwind_Reason_Code unwindCallback(struct _Unwind_Context* context, void* arg) {
    BacktraceState* state = static_cast<BacktraceState*>(arg);
    uintptr_t pc = _Unwind_GetIP(context);
    if (pc) {
        if (state->current == state->end) {
            return _URC_END_OF_STACK;
        } else {
            *state->current++ = reinterpret_cast<void*>(pc);
        }
    }
    return _URC_NO_REASON;
}

static volatile sig_atomic_t g_in_crash_handler = 0;

static void crashSignalHandler(int sig, siginfo_t* info, void* ucontext) {
    if (g_in_crash_handler) {
        _exit(128 + sig);
    }
    g_in_crash_handler = 1;
    if (g_persistent_log_fp) {
        fprintf(g_persistent_log_fp, "[NATIVE CRASH] Signal %d (%s) at addr %p\n",
                sig, strsignal(sig), info ? info->si_addr : nullptr);
        void* buffer[24];
        BacktraceState state = {buffer, buffer + 24};
        _Unwind_Backtrace(unwindCallback, &state);
        size_t count = state.current - buffer;
        for (size_t i = 0; i < count; ++i) {
            Dl_info dlInfo;
            if (dladdr(buffer[i], &dlInfo) && dlInfo.dli_fname) {
                uintptr_t offset = (uintptr_t)buffer[i] - (uintptr_t)dlInfo.dli_fbase;
                fprintf(g_persistent_log_fp, "  #%zu: %s (+0x%zx) [%s]\n",
                        i, dlInfo.dli_fname, offset, dlInfo.dli_sname ? dlInfo.dli_sname : "?");
            } else {
                fprintf(g_persistent_log_fp, "  #%zu: %p\n", i, buffer[i]);
            }
        }
        fflush(g_persistent_log_fp);
    }
    _exit(128 + sig);
}

static void installCrashHandler() {
    static bool installed = false;
    if (installed) return;
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = crashSignalHandler;
    sa.sa_flags = SA_SIGINFO | SA_RESETHAND;
    // IMPORTANT: Only hook SIGABRT! Do NOT override SIGSEGV/SIGBUS because HotSpot JVM
    // relies on its own SIGSEGV handler for null-pointer checks and safepoint polling.
    sigaction(SIGABRT, &sa, nullptr);
    installed = true;
}

static void sendLogToKotlin(const char* msg) {
    ALOGI("%s", msg);
    writePersistentLog(msg);
    if (!g_jvm || !g_callback_obj || !g_on_native_log_method) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (g_jvm->GetEnv((void**)&env, JNI_VERSION_1_6) != JNI_OK) {
        if (g_jvm->AttachCurrentThread(&env, nullptr) == JNI_OK) {
            attached = true;
        }
    }
    if (env && g_callback_obj && g_on_native_log_method) {
        jstring jmsg = env->NewStringUTF(msg);
        if (jmsg) {
            env->CallVoidMethod(g_callback_obj, g_on_native_log_method, jmsg);
            env->DeleteLocalRef(jmsg);
        }
        if (attached) {
            g_jvm->DetachCurrentThread();
        }
    }
}

static void* stdioReaderThread(void*) {
    char buf[1024];
    std::string lineBuf;
    ssize_t n;
    while ((n = read(g_pipe_fd[0], buf, sizeof(buf) - 1)) > 0) {
        buf[n] = '\0';
        for (ssize_t i = 0; i < n; i++) {
            if (buf[i] == '\n') {
                if (!lineBuf.empty()) {
                    sendLogToKotlin(lineBuf.c_str());
                    lineBuf.clear();
                }
            } else if (buf[i] != '\r') {
                lineBuf.push_back(buf[i]);
            }
        }
    }
    return nullptr;
}

// Kuras sisa isi pipa stdout/stderr langsung ke file log. Dipakai saat exit() dipanggil:
// pesan error JVM ("Error occurred during initialization of VM", dst.) sering ditulis tepat sebelum exit,
// sebelum thread pembaca sempat meneruskannya.
static void drainStdioPipe() {
    if (!g_stdio_redirected) return;
    int flags = fcntl(g_pipe_fd[0], F_GETFL, 0);
    if (flags != -1) fcntl(g_pipe_fd[0], F_SETFL, flags | O_NONBLOCK);
    char buf[1024];
    std::string line;
    ssize_t n;
    while ((n = read(g_pipe_fd[0], buf, sizeof(buf))) > 0) {
        for (ssize_t i = 0; i < n; i++) {
            if (buf[i] == '\n') {
                if (!line.empty()) {
                    writePersistentLog(line.c_str());
                    line.clear();
                }
            } else if (buf[i] != '\r') {
                line.push_back(buf[i]);
            }
        }
    }
    if (!line.empty()) writePersistentLog(line.c_str());
}

// Launcher Java (dan JVM saat System.exit) memanggil exit(). Di dalam app Android, exit() menjalankan destruktor
// statis (mis. mutex libminikin) sementara thread UI masih berjalan, sehingga proses malah abort
// ("FORTIFY: pthread_mutex_lock called on a destroyed mutex"). Setelah log dikuras, langsung _exit().
static void onProcessExit() {
    drainStdioPipe();
    writePersistentLog("[NativeJNI] exit() dipanggil oleh JVM/launcher Java. Proses dihentikan lewat _exit() agar tidak crash di destruktor statis.");
    _exit(g_exit_hint ? 1 : 0);
}

static void logBootDiagnostics(int argc, char** argv) {
    char line[320];
    FILE* mi = fopen("/proc/meminfo", "r");
    if (mi) {
        long totalKb = 0, availKb = 0, val = 0;
        char key[64], unit[16];
        while (fscanf(mi, "%63s %ld %15s", key, &val, unit) >= 2) {
            if (strcmp(key, "MemTotal:") == 0) totalKb = val;
            else if (strcmp(key, "MemAvailable:") == 0) availKb = val;
            if (totalKb && availKb) break;
        }
        fclose(mi);
        snprintf(line, sizeof(line), "[NativeJNI] RAM perangkat: total=%ld MB, tersedia=%ld MB",
                 totalKb / 1024, availKb / 1024);
        sendLogToKotlin(line);
    }
    struct rlimit rl;
    if (getrlimit(RLIMIT_AS, &rl) == 0 && rl.rlim_cur != RLIM_INFINITY) {
        snprintf(line, sizeof(line), "[NativeJNI] RLIMIT_AS = %llu MB (batas address space proses)",
                 (unsigned long long)(rl.rlim_cur / (1024 * 1024)));
        sendLogToKotlin(line);
    }
    for (int i = 0; i < argc; i++) {
        snprintf(line, sizeof(line), "[NativeJNI] arg[%d] = %.220s", i, argv[i]);
        writePersistentLog(line);
    }
}

static void startStdioRedirect() {
    if (g_stdio_redirected) return;
    if (pipe(g_pipe_fd) == 0) {
        setvbuf(stdout, nullptr, _IONBF, 0);
        setvbuf(stderr, nullptr, _IONBF, 0);
        dup2(g_pipe_fd[1], STDOUT_FILENO);
        dup2(g_pipe_fd[1], STDERR_FILENO);
        pthread_t tid;
        pthread_create(&tid, nullptr, stdioReaderThread, nullptr);
        pthread_detach(tid);
        g_stdio_redirected = true;
        atexit(onProcessExit);
    }
}

// Weak fallback symbols for MojoLauncher's libglfw.so (used if libmojoexec.so is not present)
extern "C" __attribute__((weak, visibility("default"))) int mojoexec_renderspec = 1;

extern "C" __attribute__((weak, visibility("default"))) void* mojoexec_acq_egl_handle() {
    const char* rendererSo = getenv("AETHER_RENDERER_SO");
    if (rendererSo && strlen(rendererSo) > 0) {
        void* h = dlopen(rendererSo, RTLD_LAZY | RTLD_GLOBAL);
        if (h) return h;
    }
    return dlopen("libEGL.so", RTLD_LAZY | RTLD_GLOBAL);
}

extern "C" __attribute__((weak, visibility("default"))) void* mojoexec_acq_vulkan_handle() {
    return dlopen("libvulkan.so", RTLD_LAZY | RTLD_GLOBAL);
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
    g_jvm = vm;
    return JNI_VERSION_1_6;
}

extern "C" __attribute__((visibility("default"))) ANativeWindow* aetherGetNativeWindow() {
    return g_window;
}

extern "C" __attribute__((visibility("default"))) int aetherGetWindowWidth() {
    return g_window_width;
}

extern "C" __attribute__((visibility("default"))) int aetherGetWindowHeight() {
    return g_window_height;
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeInitLogFile(JNIEnv* env, jobject thiz, jstring jLogPath) {
    const char* path = env->GetStringUTFChars(jLogPath, nullptr);
    pthread_mutex_lock(&g_log_mutex);
    if (g_persistent_log_fp) {
        fclose(g_persistent_log_fp);
        g_persistent_log_fp = nullptr;
    }
    if (path && strlen(path) > 0) {
        g_persistent_log_fp = fopen(path, "w");
    }
    pthread_mutex_unlock(&g_log_mutex);
    env->ReleaseStringUTFChars(jLogPath, path);
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeChdir(JNIEnv* env, jobject thiz, jstring jDir) {
    const char* dir = env->GetStringUTFChars(jDir, nullptr);
    if (dir && strlen(dir) > 0) {
        chdir(dir);
    }
    env->ReleaseStringUTFChars(jDir, dir);
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeRegisterCallback(JNIEnv* env, jobject thiz, jobject callback) {
    if (g_callback_obj) {
        env->DeleteGlobalRef(g_callback_obj);
        g_callback_obj = nullptr;
        g_on_native_log_method = nullptr;
    }
    if (callback) {
        g_callback_obj = env->NewGlobalRef(callback);
        jclass cls = env->GetObjectClass(callback);
        g_on_native_log_method = env->GetMethodID(cls, "onNativeLog", "(Ljava/lang/String;)V");
        env->DeleteLocalRef(cls);
        startStdioRedirect();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSetSurface(JNIEnv* env, jobject thiz, jobject surface, jint width, jint height) {
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
    if (g_surface_global) {
        env->DeleteGlobalRef(g_surface_global);
        g_surface_global = nullptr;
    }

    if (surface != nullptr) {
        g_surface_global = env->NewGlobalRef(surface);
        g_window = ANativeWindow_fromSurface(env, surface);
        g_window_width = width > 0 ? width : 1280;
        g_window_height = height > 0 ? height : 720;
        if (g_window) {
            ANativeWindow_setBuffersGeometry(g_window, g_window_width, g_window_height, WINDOW_FORMAT_RGBA_8888);
        }

        char buf[160];
        snprintf(buf, sizeof(buf), "[NativeJNI] ANativeWindow bound (%dx%d)", g_window_width, g_window_height);
        sendLogToKotlin(buf);

        if (p_dnb_surface_created && g_dnb_initialized && g_dnb_glfw_class) {
            p_dnb_surface_created(env, g_dnb_glfw_class, g_surface_global);
            if (p_dnb_surface_updated) {
                p_dnb_surface_updated(env, g_dnb_glfw_class);
            }
        } else if (p_set_window && g_window) {
            p_set_window(g_window, g_window_width, g_window_height);
        }
    } else {
        if (p_dnb_surface_destroyed && g_dnb_initialized && g_dnb_glfw_class) {
            p_dnb_surface_destroyed(env, g_dnb_glfw_class);
        }
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSetEnv(JNIEnv* env, jobject thiz, jstring jkey, jstring jval) {
    const char* key = env->GetStringUTFChars(jkey, nullptr);
    const char* val = env->GetStringUTFChars(jval, nullptr);
    setenv(key, val, 1);
    env->ReleaseStringUTFChars(jkey, key);
    env->ReleaseStringUTFChars(jval, val);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeLoadRendererAndGlfw(
    JNIEnv* env,
    jobject thiz,
    jstring jRendererPath,
    jstring jGlfwShimPath
) {
    const char* rendererPath = env->GetStringUTFChars(jRendererPath, nullptr);
    const char* glfwPath = env->GetStringUTFChars(jGlfwShimPath, nullptr);

    bool ok = false;
    if (rendererPath && strlen(rendererPath) > 0) {
        sendLogToKotlin("[NativeJNI] Calling dlopen on Renderer...");
        void* rendererHandle = dlopen(rendererPath, RTLD_NOW | RTLD_GLOBAL);
        if (rendererHandle) {
            setenv("AETHER_RENDERER_SO", rendererPath, 1);
            char buf[256];
            snprintf(buf, sizeof(buf), "[NativeJNI] Loaded Renderer: %s", rendererPath);
            sendLogToKotlin(buf);
            ok = true;
        } else {
            char buf[360];
            snprintf(buf, sizeof(buf), "[NativeJNI] Renderer dlopen error: %s", dlerror());
            sendLogToKotlin(buf);
        }
    }

    if (glfwPath && strlen(glfwPath) > 0) {
        sendLogToKotlin("[NativeJNI] Calling dlopen on GLFW bridge...");
        void* glfwHandle = dlopen(glfwPath, RTLD_NOW | RTLD_GLOBAL);
        if (glfwHandle) {
            p_dnb_init = (dnb_glfw_init_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_initialize");
            p_dnb_surface_created = (dnb_surface_created_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_nativeSurfaceCreated");
            p_dnb_surface_updated = (dnb_surface_updated_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_nativeSurfaceUpdated");
            p_dnb_surface_destroyed = (dnb_surface_destroyed_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_nativeSurfaceDestroyed");
            p_dnb_mouse_pos = (dnb_mouse_pos_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_sendMousePosition0__DD");
            p_dnb_mouse_btn = (dnb_mouse_btn_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_sendMouseEvent");
            p_dnb_key_event = (dnb_key_event_t)dlsym(glfwHandle, "Java_git_artdeell_dnbootstrap_glfw_GLFW_sendKeyEvent");

            p_set_window = (glfw_set_window_ptr_t)dlsym(glfwHandle, "boatSetNativeWindow");
            if (!p_set_window) p_set_window = (glfw_set_window_ptr_t)dlsym(glfwHandle, "pojavSetNativeWindow");
            p_cursor_pos = (glfw_cursor_pos_t)dlsym(glfwHandle, "boatCursorPos");
            p_mouse_btn = (glfw_mouse_btn_t)dlsym(glfwHandle, "boatMouseButton");
            p_key_event = (glfw_key_event_t)dlsym(glfwHandle, "boatKeyEvent");

            if (p_dnb_surface_created) {
                if (!g_dnb_glfw_class) {
                    jclass localCls = env->FindClass("git/artdeell/dnbootstrap/glfw/GLFW");
                    if (localCls) {
                        g_dnb_glfw_class = (jclass)env->NewGlobalRef(localCls);
                        env->DeleteLocalRef(localCls);
                    } else {
                        env->ExceptionClear();
                        sendLogToKotlin("[NativeJNI] ERROR: git/artdeell/dnbootstrap/glfw/GLFW class not found!");
                    }
                }
                if (p_dnb_init && !g_dnb_initialized && g_dnb_glfw_class) {
                    sendLogToKotlin("[NativeJNI] Initializing Mojo/DNBootstrap GLFW with valid jclass...");
                    jboolean initOk = p_dnb_init(env, g_dnb_glfw_class);
                    g_dnb_initialized = (initOk == JNI_TRUE);
                    char initBuf[128];
                    snprintf(initBuf, sizeof(initBuf), "[NativeJNI] Mojo GLFW_initialize returned: %d", (int)initOk);
                    sendLogToKotlin(initBuf);
                }
                sendLogToKotlin("[NativeJNI] Mojo/DNBootstrap GLFW Bridge bound!");
                if (g_surface_global && g_dnb_glfw_class && g_dnb_initialized) {
                    p_dnb_surface_created(env, g_dnb_glfw_class, g_surface_global);
                    if (p_dnb_surface_updated) {
                        p_dnb_surface_updated(env, g_dnb_glfw_class);
                    }
                }
            } else {
                sendLogToKotlin("[NativeJNI] Legacy Boat/Pojav GLFW Bridge bound!");
                if (g_window && p_set_window) {
                    p_set_window(g_window, g_window_width, g_window_height);
                }
            }
        } else {
            char buf[360];
            snprintf(buf, sizeof(buf), "[NativeJNI] GLFW dlopen error: %s", dlerror());
            sendLogToKotlin(buf);
        }
    }

    env->ReleaseStringUTFChars(jRendererPath, rendererPath);
    env->ReleaseStringUTFChars(jGlfwShimPath, glfwPath);
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSendCursorPos(JNIEnv* env, jobject thiz, jdouble x, jdouble y) {
    g_cursor_x = x;
    g_cursor_y = y;
    if (p_dnb_mouse_pos && g_dnb_initialized && g_dnb_glfw_class) {
        p_dnb_mouse_pos(env, g_dnb_glfw_class, x, y);
    } else if (p_cursor_pos) {
        p_cursor_pos(x, y);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSendMouseButton(JNIEnv* env, jobject thiz, jint button, jboolean isDown) {
    if (p_dnb_mouse_btn && g_dnb_initialized && g_dnb_glfw_class) {
        p_dnb_mouse_btn(env, g_dnb_glfw_class, button, isDown ? 1 : 0, 0);
    } else if (p_mouse_btn) {
        p_mouse_btn(button, isDown ? 1 : 0, 0);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSendKeyEvent(JNIEnv* env, jobject thiz, jint glfwKeyCode, jint scancode, jboolean isDown) {
    if (p_dnb_key_event && g_dnb_initialized && g_dnb_glfw_class) {
        p_dnb_key_event(env, g_dnb_glfw_class, glfwKeyCode, scancode, isDown ? 1 : 0, 0);
    } else if (p_key_event) {
        p_key_event(glfwKeyCode, scancode, isDown ? 1 : 0, 0);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativePreloadJreGlobal(
    JNIEnv* env,
    jobject thiz,
    jstring jRuntimeDir
) {
    const char* rtDir = env->GetStringUTFChars(jRuntimeDir, nullptr);
    if (!rtDir || strlen(rtDir) == 0) {
        if (rtDir) env->ReleaseStringUTFChars(jRuntimeDir, rtDir);
        return;
    }

    const char* relLibs[] = {
        "lib/server/libjvm.so",
        "lib/client/libjvm.so",
        "lib/libverify.so",
        "lib/libjava.so",
        "lib/libnet.so",
        "lib/libnio.so",
        "lib/libfreetype.so",
        "lib/libawt.so",
        "lib/libawt_headless.so",
        "lib/libfontmanager.so"
    };

    for (const char* rel : relLibs) {
        std::string fullPath = std::string(rtDir) + "/" + rel;
        if (access(fullPath.c_str(), F_OK) == 0) {
            void* h = dlopen(fullPath.c_str(), RTLD_NOW | RTLD_GLOBAL);
            char buf[360];
            if (h) {
                snprintf(buf, sizeof(buf), "[NativeJNI] RTLD_GLOBAL loaded: %s", rel);
            } else {
                snprintf(buf, sizeof(buf), "[NativeJNI] RTLD_GLOBAL note (%s): %s", rel, dlerror());
            }
            sendLogToKotlin(buf);
        }
    }

    env->ReleaseStringUTFChars(jRuntimeDir, rtDir);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeLaunchJli(
    JNIEnv* env,
    jobject thiz,
    jstring jLibJliPath,
    jobjectArray jArgs
) {
    startStdioRedirect();
    const char* libJliPath = env->GetStringUTFChars(jLibJliPath, nullptr);
    sendLogToKotlin("[NativeJNI] Calling dlopen on libjli.so...");
    void* jliHandle = dlopen(libJliPath, RTLD_NOW | RTLD_GLOBAL);
    if (!jliHandle) {
        char errBuf[360];
        snprintf(errBuf, sizeof(errBuf), "[NativeJNI] Failed to dlopen libjli.so: %s", dlerror());
        sendLogToKotlin(errBuf);
        env->ReleaseStringUTFChars(jLibJliPath, libJliPath);
        return -1;
    }

    auto jliLaunch = (JLI_Launch_func)dlsym(jliHandle, "JLI_Launch");
    if (!jliLaunch) {
        sendLogToKotlin("[NativeJNI] JLI_Launch symbol missing in libjli.so!");
        env->ReleaseStringUTFChars(jLibJliPath, libJliPath);
        return -2;
    }

    jsize argc = env->GetArrayLength(jArgs);
    std::vector<std::string> argStrings;
    std::vector<char*> argv;
    argStrings.reserve(argc);
    argv.reserve(argc);

    for (jsize i = 0; i < argc; i++) {
        auto jstr = (jstring)env->GetObjectArrayElement(jArgs, i);
        const char* raw = env->GetStringUTFChars(jstr, nullptr);
        argStrings.emplace_back(raw);
        env->ReleaseStringUTFChars(jstr, raw);
        env->DeleteLocalRef(jstr);
    }
    for (auto& s : argStrings) {
        argv.push_back(const_cast<char*>(s.c_str()));
    }

    installCrashHandler();
    logBootDiagnostics((int)argc, argv.data());
    {
        char argInfo[256];
        snprintf(argInfo, sizeof(argInfo), "[NativeJNI] Invoking JLI_Launch on 8MB stack thread (argc=%d, main=%s)...",
                 (int)argc, argc > 0 ? argv[argc - 1] : "?");
        sendLogToKotlin(argInfo);
    }
    env->ReleaseStringUTFChars(jLibJliPath, libJliPath);

    struct JliThreadArgs {
        JLI_Launch_func fn;
        int argc;
        char** argv;
        int ret;
    };

    JliThreadArgs tArgs{jliLaunch, (int)argc, argv.data(), -99};

    auto threadEntry = [](void* ptr) -> void* {
        auto* a = static_cast<JliThreadArgs*>(ptr);
        a->ret = a->fn(
            a->argc, a->argv,
            0, nullptr,
            0, nullptr,
            "1.21.0",
            "1.21",
            "java",
            "openjdk",
            JNI_FALSE,
            JNI_FALSE,
            JNI_FALSE,
            0
        );
        return nullptr;
    };

    pthread_t jliThread;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr, 8 * 1024 * 1024);
    if (pthread_create(&jliThread, &attr, threadEntry, &tArgs) == 0) {
        pthread_join(jliThread, nullptr);
        pthread_attr_destroy(&attr);
        {
            char rb[96];
            snprintf(rb, sizeof(rb), "[NativeJNI] JLI_Launch selesai, kode keluar=%d", tArgs.ret);
            sendLogToKotlin(rb);
        }
        return tArgs.ret;
    } else {
        pthread_attr_destroy(&attr);
        return jliLaunch(
            argc, argv.data(),
            0, nullptr,
            0, nullptr,
            "1.21.0",
            "1.21",
            "java",
            "openjdk",
            JNI_FALSE,
            JNI_FALSE,
            JNI_FALSE,
            0
        );
    }
}
