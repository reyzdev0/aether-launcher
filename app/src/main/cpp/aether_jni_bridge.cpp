#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <string>
#include <vector>
#include <unistd.h>
#include <pthread.h>
#include <fcntl.h>

#define LOG_TAG "AetherJNI"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static ANativeWindow* g_window = nullptr;
static int g_window_width = 1280;
static int g_window_height = 720;
static double g_cursor_x = 640.0;
static double g_cursor_y = 360.0;
static JavaVM* g_jvm = nullptr;
static jobject g_callback_obj = nullptr;
static jmethodID g_on_native_log_method = nullptr;
static bool g_stdio_redirected = false;
static int g_pipe_fd[2] = {-1, -1};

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

typedef void (*glfw_set_window_ptr_t)(ANativeWindow* win, int w, int h);
typedef void (*glfw_cursor_pos_t)(double x, double y);
typedef void (*glfw_mouse_btn_t)(int button, int action, int mods);
typedef void (*glfw_key_event_t)(int key, int scancode, int action, int mods);

static glfw_set_window_ptr_t p_set_window = nullptr;
static glfw_cursor_pos_t p_cursor_pos = nullptr;
static glfw_mouse_btn_t p_mouse_btn = nullptr;
static glfw_key_event_t p_key_event = nullptr;

static void sendLogToKotlin(const char* msg) {
    ALOGI("%s", msg);
    if (!g_jvm || !g_callback_obj || !g_on_native_log_method) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (g_jvm->GetEnv((void**)&env, JNI_VERSION_1_6) != JNI_OK) {
        if (g_jvm->AttachCurrentThread(&env, nullptr) == JNI_OK) {
            attached = true;
        }
    }
    if (env) {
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
    }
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
Java_com_aether_launcher_jni_AetherNativeBridge_nativeRegisterCallback(JNIEnv* env, jobject thiz, jobject callback) {
    if (g_callback_obj) {
        env->DeleteGlobalRef(g_callback_obj);
        g_callback_obj = nullptr;
    }
    if (callback) {
        g_callback_obj = env->NewGlobalRef(callback);
        jclass cls = env->GetObjectClass(callback);
        g_on_native_log_method = env->GetMethodID(cls, "onNativeLog", "(Ljava/lang/String;)V");
    }
    startStdioRedirect();
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSetSurface(JNIEnv* env, jobject thiz, jobject surface, jint width, jint height) {
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
    if (surface != nullptr) {
        g_window = ANativeWindow_fromSurface(env, surface);
        g_window_width = width > 0 ? width : 1280;
        g_window_height = height > 0 ? height : 720;
        ANativeWindow_setBuffersGeometry(g_window, g_window_width, g_window_height, WINDOW_FORMAT_RGBA_8888);

        char buf[160];
        snprintf(buf, sizeof(buf), "[NativeJNI] ANativeWindow bound (%dx%d)", g_window_width, g_window_height);
        sendLogToKotlin(buf);

        if (p_set_window) {
            p_set_window(g_window, g_window_width, g_window_height);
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
        void* rendererHandle = dlopen(rendererPath, RTLD_NOW | RTLD_GLOBAL);
        if (rendererHandle) {
            char buf[256];
            snprintf(buf, sizeof(buf), "[NativeJNI] Loaded Renderer: %s", rendererPath);
            sendLogToKotlin(buf);
            ok = true;
        } else {
            char buf[256];
            snprintf(buf, sizeof(buf), "[NativeJNI] Renderer note: %s", dlerror());
            sendLogToKotlin(buf);
        }
    }

    if (glfwPath && strlen(glfwPath) > 0) {
        void* glfwHandle = dlopen(glfwPath, RTLD_NOW | RTLD_GLOBAL);
        if (glfwHandle) {
            p_set_window = (glfw_set_window_ptr_t)dlsym(glfwHandle, "boatSetNativeWindow");
            if (!p_set_window) p_set_window = (glfw_set_window_ptr_t)dlsym(glfwHandle, "pojavSetNativeWindow");
            p_cursor_pos = (glfw_cursor_pos_t)dlsym(glfwHandle, "boatCursorPos");
            p_mouse_btn = (glfw_mouse_btn_t)dlsym(glfwHandle, "boatMouseButton");
            p_key_event = (glfw_key_event_t)dlsym(glfwHandle, "boatKeyEvent");
            sendLogToKotlin("[NativeJNI] LWJGL/GLFW Android Bridge bound!");
            if (g_window && p_set_window) {
                p_set_window(g_window, g_window_width, g_window_height);
            }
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
    if (p_cursor_pos) {
        p_cursor_pos(x, y);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSendMouseButton(JNIEnv* env, jobject thiz, jint button, jboolean isDown) {
    if (p_mouse_btn) {
        p_mouse_btn(button, isDown ? 1 : 0, 0);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_aether_launcher_jni_AetherNativeBridge_nativeSendKeyEvent(JNIEnv* env, jobject thiz, jint glfwKeyCode, jint scancode, jboolean isDown) {
    if (p_key_event) {
        p_key_event(glfwKeyCode, scancode, isDown ? 1 : 0, 0);
    }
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

    sendLogToKotlin("[NativeJNI] Invoking JLI_Launch in-process...");
    env->ReleaseStringUTFChars(jLibJliPath, libJliPath);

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
