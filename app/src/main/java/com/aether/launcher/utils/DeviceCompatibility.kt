package com.aether.launcher.utils

import android.app.ActivityManager
import android.content.Context
import android.os.Build

object DeviceCompatibility {

    fun isHelioP35OrLowEnd(): Boolean {
        val hw = Build.HARDWARE.lowercase()
        val board = Build.BOARD.lowercase()
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.lowercase()
        } else ""

        return hw.contains("mt6765") ||
               board.contains("mt6765") ||
               soc.contains("mt6765") ||
               hw.contains("powervr")
    }

    fun getSafeRamAllocationMb(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024 * 1024)).toInt()

        return when {
            totalMb <= 3072 -> 1280
            totalMb <= 4096 -> 1792
            totalMb <= 6144 -> 3072
            else -> 4096
        }
    }

    fun getDeviceSummary(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        return "${Build.MODEL} | Android ${Build.VERSION.RELEASE} | $abi | ${Build.HARDWARE}"
    }
}
