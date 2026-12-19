package com.aether.launcher.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mencari tahu kenapa proses game (:game) mati tiba-tiba.
 *
 * Sumber informasi:
 *  1. ApplicationExitInfo (Android 11+): alasan kematian proses + tombstone untuk crash native.
 *  2. hs_err_*.log yang ditulis JVM saat crash.
 *  3. last_java_crash.txt untuk exception Java yang tidak tertangani di proses game.
 *  4. Ekor last_game_boot.log (log native sebelum proses mati).
 */
object CrashReporter {

    class Report(val timestamp: Long, val title: String, val text: String)

    // ------------------------------------------------------------------ Di proses game

    fun installJavaHandler(paths: AetherPaths) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                paths.logsDir.mkdirs()
                File(paths.logsDir, "last_java_crash.txt").writeText(
                    "Thread: ${thread.name}\nWaktu: ${formatTime(System.currentTimeMillis())}\n\n" +
                        Log.getStackTraceString(error)
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    // ------------------------------------------------------------------ Di proses launcher

    /**
     * Kembalikan laporan untuk kematian abnormal proses game yang terjadi setelah [afterTimestamp],
     * atau null kalau tidak ada. [instanceInfo] = ringkasan konfigurasi saat itu (instance, Java, RAM, renderer).
     */
    fun collect(context: Context, paths: AetherPaths, afterTimestamp: Long, instanceInfo: String): Report? {
        val exit: ApplicationExitInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                am.getHistoricalProcessExitReasons(context.packageName, 0, 12)
                    .firstOrNull { it.processName.endsWith(":game") && it.timestamp > afterTimestamp && isAbnormal(it) }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val hsErr = paths.logsDir.listFiles { f -> f.isFile && f.name.startsWith("hs_err_") }
            ?.filter { it.lastModified() > afterTimestamp }
            ?.maxByOrNull { it.lastModified() }
        val javaCrash = File(paths.logsDir, "last_java_crash.txt").takeIf { it.exists() && it.lastModified() > afterTimestamp }

        if (exit == null && hsErr == null && javaCrash == null) return null

        val timestamp = maxOf(exit?.timestamp ?: 0L, hsErr?.lastModified() ?: 0L, javaCrash?.lastModified() ?: 0L)
        val title = if (exit != null) "${reasonName(exit.reason)}${signalSuffix(exit)}" else if (hsErr != null) "Crash JVM (hs_err)" else "Exception Java"

        val bootTail = tail(File(paths.logsDir, "last_game_boot.log"), 40)
        val jvmBootTail = tail(File(paths.logsDir, "jvm_boot.log"), 30)
        val traceLines = if (exit != null) readTrace(exit) else emptyList()
        val hsErrHead = hsErr?.let { head(it, 45) }

        val sb = StringBuilder()
        sb.appendLine("=== AETHER CRASH REPORT ===")
        sb.appendLine("Waktu     : ${formatTime(timestamp)}")
        sb.appendLine("Perangkat : ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.joinToString()}")
        sb.appendLine("Konfigurasi: $instanceInfo")
        sb.appendLine()
        sb.appendLine("-- Penyebab terdeteksi --")
        if (exit != null) {
            sb.appendLine("Alasan   : ${reasonName(exit.reason)}")
            sb.appendLine("Status   : ${exit.status}${signalName(exit.status)?.let { " ($it)" } ?: ""}")
            if (!exit.description.isNullOrBlank()) sb.appendLine("Deskripsi: ${exit.description}")
            sb.appendLine("Memori   : PSS ${exit.pss / 1024} MB, RSS ${exit.rss / 1024} MB")
        } else {
            sb.appendLine("Android tidak mencatat alasan kematian proses (Android < 11 atau data sudah dihapus).")
        }
        sb.appendLine()
        sb.appendLine("-- Analisis cepat --")
        diagnose(exit, traceLines, bootTail, hsErr != null, javaCrash != null, instanceInfo).forEach { sb.appendLine("* $it") }

        if (traceLines.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("-- Tombstone (string penting) --")
            traceLines.forEach { sb.appendLine(it) }
        }
        if (hsErrHead != null) {
            sb.appendLine()
            sb.appendLine("-- hs_err (${hsErr?.name}) --")
            sb.appendLine(hsErrHead)
        }
        if (javaCrash != null) {
            sb.appendLine()
            sb.appendLine("-- Exception Java --")
            sb.appendLine(head(javaCrash, 40))
        }
        if (jvmBootTail.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("-- Log startup JVM (jvm_boot.log, baris terakhir = tahap terakhir yang berhasil) --")
            sb.appendLine(jvmBootTail)
        }
        sb.appendLine()
        sb.appendLine("-- Ekor log boot (last_game_boot.log) --")
        sb.appendLine(if (bootTail.isBlank()) "(kosong)" else bootTail)

        val text = sb.toString()
        try {
            paths.logsDir.mkdirs()
            File(paths.logsDir, "crash_report_$timestamp.txt").writeText(text)
        } catch (_: Exception) {
        }
        return Report(timestamp, title, text)
    }

    fun latestSavedReport(paths: AetherPaths): String? {
        val f = paths.logsDir.listFiles { x -> x.isFile && x.name.startsWith("crash_report_") }
            ?.maxByOrNull { it.lastModified() } ?: return null
        return try {
            f.readText()
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ Analisis

    private fun diagnose(
        exit: ApplicationExitInfo?,
        trace: List<String>,
        bootTail: String,
        hasHsErr: Boolean,
        hasJavaCrash: Boolean,
        info: String
    ): List<String> {
        val hints = ArrayList<String>()
        val blob = trace.joinToString("\n")

        if (exit != null) {
            when (exit.reason) {
                ApplicationExitInfo.REASON_LOW_MEMORY ->
                    hints.add("Proses dimatikan sistem karena RAM habis. Turunkan alokasi RAM di Settings > Java & Memory dan tutup aplikasi lain.")
                ApplicationExitInfo.REASON_SIGNALED ->
                    if (exit.status == 9) hints.add("Proses dibunuh dengan SIGKILL. Biasanya kehabisan RAM (low memory killer) atau dihentikan sistem. Coba turunkan alokasi RAM.")
                    else hints.add("Proses dihentikan oleh sinyal ${exit.status}${signalName(exit.status)?.let { " ($it)" } ?: ""}.")
                ApplicationExitInfo.REASON_EXIT_SELF ->
                    hints.add("Proses memanggil exit(${exit.status}) sendiri. Untuk JVM ini biasanya gagal inisialisasi VM, mis. argumen JVM tidak valid atau heap tidak bisa dialokasikan. Cek baris terakhir log boot.")
                ApplicationExitInfo.REASON_CRASH_NATIVE -> {
                    when (exit.status) {
                        11 -> hints.add("Crash native SIGSEGV (akses memori tidak valid).")
                        6 -> hints.add("Crash native SIGABRT (abort dipanggil).")
                        4 -> hints.add("Crash native SIGILL (instruksi CPU tidak didukung). Runtime atau library mungkin dibuat untuk arsitektur/CPU lain.")
                        7 -> hints.add("Crash native SIGBUS (akses memori tidak sejajar atau file ter-map hilang).")
                        31 -> hints.add("SIGSYS: syscall diblokir sistem (seccomp). Ada fungsi JVM/library yang tidak diizinkan Android di perangkat ini.")
                        else -> hints.add("Crash native, sinyal ${exit.status}.")
                    }
                    when {
                        blob.contains("libjvm") -> hints.add("Crash terjadi di dalam JVM (libjvm.so). Kemungkinan runtime Java tidak cocok dengan perangkat atau argumen JVM bermasalah. Coba JRE lain (Reinstall) atau kurangi argumen JVM kustom.")
                        blob.contains("libltw") || blob.contains("libGL") || blob.contains("libEGL") || blob.contains("libvulkan") ->
                            hints.add("Crash terjadi di renderer/driver grafis. Coba ganti Renderer di Settings > Graphics.")
                        blob.contains("libjli") -> hints.add("Crash terjadi di launcher Java (libjli.so), biasanya saat memulai JVM.")
                        blob.contains("libaether") -> hints.add("Crash terjadi di jembatan native Aether (libaether_jni.so).")
                    }
                }
                ApplicationExitInfo.REASON_CRASH -> hints.add("Exception Java tidak tertangani di proses game, lihat bagian Exception Java di bawah.")
                ApplicationExitInfo.REASON_ANR -> hints.add("Proses tidak merespons (ANR).")
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> hints.add("Proses gagal diinisialisasi oleh sistem.")
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> hints.add("Proses dimatikan karena memakai resource berlebihan.")
            }
        }
        if (hasHsErr) hints.add("JVM menulis file hs_err, bagian awalnya ada di bawah. Cari baris 'Problematic frame' dan 'SIGSEGV/Internal Error'.")
        if (hasJavaCrash) hints.add("Ada exception Java yang tidak tertangani.")

        val lines = bootTail.lines().filter { it.isNotBlank() }
        val last = lines.lastOrNull().orEmpty()
        if (last.contains("Invoking JLI_Launch")) {
            hints.add("Log boot berhenti tepat setelah JLI_Launch dan JVM tidak mencetak apa pun. Artinya proses mati sangat awal, sebelum JVM sempat melaporkan error.")
        }
        if (lines.any { it.contains("Error occurred during initialization of VM") || it.contains("Could not reserve enough space") }) {
            hints.add("JVM gagal inisialisasi: kemungkinan Xmx/alokasi RAM terlalu besar untuk address space perangkat. Turunkan RAM.")
        }
        if (lines.any { it.contains("Unrecognized VM option") || it.contains("Unrecognized option") }) {
            hints.add("Ada argumen JVM yang tidak dikenal oleh versi Java ini. Cek JVM arguments di Settings.")
        }
        if (lines.any { it.contains("Could not create the Java Virtual Machine") }) {
            hints.add("JVM gagal dibuat (JNI_CreateJavaVM menolak). Lihat 'Log startup JVM' di bawah: baris terakhirnya menunjukkan tahap yang gagal. Yang bisa dicoba: turunkan alokasi RAM, isi JVM arguments dengan -XX:+UseSerialGC (lebih ringan dari G1), atau pakai runtime Java lain.")
        }
        if (lines.any { it.contains("destroyed mutex") || it.contains("FORTIFY") }) {
            hints.add("Ada crash sekunder (FORTIFY mutex) akibat exit() dipanggil di proses Android. Versi ini sudah menghentikan proses lewat _exit(), jadi crash itu tidak seharusnya muncul lagi.")
        }
        if (lines.any { it.contains("exit() dipanggil") }) {
            hints.add("Log native mencatat exit() dipanggil, jadi bukan crash sinyal.")
        }
        if (hints.isEmpty()) hints.add("Penyebab belum bisa disimpulkan otomatis. Kirim laporan ini apa adanya.")
        return hints
    }

    // ------------------------------------------------------------------ Util

    private fun isAbnormal(info: ApplicationExitInfo): Boolean = when (info.reason) {
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_SIGNALED,
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> true
        ApplicationExitInfo.REASON_EXIT_SELF -> info.status != 0
        else -> false
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH (exception Java)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF (exit dipanggil)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        else -> "REASON_$reason"
    }

    private fun signalName(sig: Int): String? = when (sig) {
        4 -> "SIGILL"
        6 -> "SIGABRT"
        7 -> "SIGBUS"
        8 -> "SIGFPE"
        9 -> "SIGKILL"
        11 -> "SIGSEGV"
        15 -> "SIGTERM"
        31 -> "SIGSYS"
        else -> null
    }

    private fun signalSuffix(info: ApplicationExitInfo): String {
        val name = if (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || info.reason == ApplicationExitInfo.REASON_SIGNALED) {
            signalName(info.status)
        } else null
        return if (name != null) " ($name)" else if (info.reason == ApplicationExitInfo.REASON_EXIT_SELF) " (kode ${info.status})" else ""
    }

    /** Ambil string yang terbaca dari tombstone (format protobuf) lalu saring yang relevan. */
    private fun readTrace(info: ApplicationExitInfo): List<String> {
        return try {
            val stream = info.traceInputStream ?: return emptyList()
            val bytes = stream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (out.size() < 600_000) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val text = String(bytes, Charsets.ISO_8859_1)
            val interesting = Regex("(SIG|signal|abort|Abort|fault|\\.so|/data/|Java_|JNI|JVM|JLI|libc|__)")
            Regex("[\\x20-\\x7e]{6,}").findAll(text)
                .map { it.value }
                .filter { interesting.containsMatchIn(it) }
                .distinct()
                .take(60)
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun tail(file: File, lines: Int): String = try {
        if (file.exists()) file.readLines().takeLast(lines).joinToString("\n") else ""
    } catch (_: Exception) {
        ""
    }

    private fun head(file: File, lines: Int): String = try {
        file.useLines { seq -> seq.take(lines).joinToString("\n") }
    } catch (_: Exception) {
        ""
    }

    private fun formatTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))
}
