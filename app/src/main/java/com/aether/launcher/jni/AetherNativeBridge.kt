package com.aether.launcher.jni

import android.view.Surface

object AetherNativeBridge {
    var isNativeLoaded = false
        private set

    init {
        try {
            System.loadLibrary("aether_jni")
            isNativeLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            isNativeLoaded = false
        }
    }

    interface NativeLogCallback {
        fun onNativeLog(message: String)
    }

    external fun nativeInitLogFile(logPath: String)
    external fun nativeChdir(dir: String)
    external fun nativeRegisterCallback(callback: NativeLogCallback?)
    external fun nativeSetSurface(surface: Surface?, width: Int, height: Int)
    external fun nativeSetEnv(key: String, value: String)
    external fun nativeLoadRendererAndGlfw(rendererPath: String, glfwShimPath: String): Boolean
    external fun nativeSendCursorPos(x: Double, y: Double)
    external fun nativeSendMouseButton(button: Int, isDown: Boolean)
    external fun nativeSendKeyEvent(glfwKeyCode: Int, scancode: Int, isDown: Boolean)
    external fun nativePreloadJreGlobal(runtimeDir: String)
    external fun nativeLaunchJli(libJliPath: String, args: Array<String>): Int

    fun mapKeyNameToGlfw(keyCodeName: String): Int {
        return when (keyCodeName.uppercase()) {
            "KEY_SPACE", "SPACE" -> 32
            "KEY_APOSTROPHE", "KEY_'" -> 39
            "KEY_COMMA", "KEY_," -> 44
            "KEY_MINUS", "KEY_-" -> 45
            "KEY_PERIOD", "KEY_." -> 46
            "KEY_SLASH", "KEY_/" -> 47
            "KEY_0" -> 48
            "KEY_1" -> 49
            "KEY_2" -> 50
            "KEY_3" -> 51
            "KEY_4" -> 52
            "KEY_5" -> 53
            "KEY_6" -> 54
            "KEY_7" -> 55
            "KEY_8" -> 56
            "KEY_9" -> 57
            "KEY_SEMICOLON", "KEY_;" -> 59
            "KEY_EQUAL", "KEY_=" -> 61
            "KEY_A" -> 65
            "KEY_B" -> 66
            "KEY_C" -> 67
            "KEY_D" -> 68
            "KEY_E" -> 69
            "KEY_F" -> 70
            "KEY_G" -> 71
            "KEY_H" -> 72
            "KEY_I" -> 73
            "KEY_J" -> 74
            "KEY_K" -> 75
            "KEY_L" -> 76
            "KEY_M" -> 77
            "KEY_N" -> 78
            "KEY_O" -> 79
            "KEY_P" -> 80
            "KEY_Q" -> 81
            "KEY_R" -> 82
            "KEY_S" -> 83
            "KEY_T" -> 84
            "KEY_U" -> 85
            "KEY_V" -> 86
            "KEY_W" -> 87
            "KEY_X" -> 88
            "KEY_Y" -> 89
            "KEY_Z" -> 90
            "KEY_LEFT_BRACKET", "KEY_[" -> 91
            "KEY_BACKSLASH", "KEY_\\" -> 92
            "KEY_RIGHT_BRACKET", "KEY_]" -> 93
            "KEY_GRAVE_ACCENT", "KEY_~" -> 96
            "KEY_ESCAPE", "ESC" -> 256
            "KEY_ENTER", "ENTER" -> 257
            "KEY_TAB", "TAB" -> 258
            "KEY_BACKSPACE", "BACKSPACE" -> 259
            "KEY_F1", "F1" -> 290
            "KEY_F2", "F2" -> 291
            "KEY_F3", "F3" -> 292
            "KEY_F4", "F4" -> 293
            "KEY_F5", "F5" -> 294
            "KEY_F11", "F11" -> 300
            "KEY_LEFTSHIFT" -> 340
            "KEY_LEFTCTRL" -> 341
            else -> 0
        }
    }
}
