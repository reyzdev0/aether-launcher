package com.aether.launcher

import android.app.Application
import android.content.Intent
import android.os.Build
import java.io.File

class AetherApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        setupGlobalCrashHandler()
    }

    private fun setupGlobalCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildString {
                    appendLine("=== AETHER LAUNCHER CRASH REPORT ===")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Hardware/Board: ${Build.HARDWARE} / ${Build.BOARD}")
                    appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
                    appendLine("Thread: ${thread.name}")
                    appendLine("------------------------------------")
                    appendLine(throwable.stackTraceToString())
                }

                // Simpan ke file log internal yang aman tanpa butuh izin storage
                val logDir = getExternalFilesDir(null) ?: filesDir
                File(logDir, "aether_crash_log.txt").writeText(report)
            } catch (_: Exception) {
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
