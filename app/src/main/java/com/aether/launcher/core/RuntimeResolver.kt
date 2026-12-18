package com.aether.launcher.core

import com.aether.launcher.model.JavaRuntimeOption
import com.aether.launcher.model.LaunchConfig
import org.json.JSONObject
import java.io.File

/**
 * Menentukan JRE yang dipakai untuk sebuah instance.
 *
 * Urutan sumber versi Java yang dibutuhkan:
 * 1. `javaVersion.majorVersion` di JSON versi Mojang (paling akurat),
 * 2. kalau profil Fabric: JSON versi dasarnya (inheritsFrom),
 * 3. tebakan dari ID versi (1.21.x, 26.x, 24w14a, ...).
 */
object RuntimeResolver {

    data class Resolution(
        val option: JavaRuntimeOption,
        val requiredMajor: Int,
        /** true bila pilihan manual user ditimpa karena versinya mewajibkan JRE lain. */
        val overridden: Boolean,
        val note: String
    )

    fun resolve(paths: AetherPaths, config: LaunchConfig): Resolution {
        val required = requiredMajor(paths, config.selectedVersion)

        // Minecraft 26.x ke atas: wajib JRE 25, apa pun pilihan user.
        if (required >= 25) {
            val overridden = !config.autoJava && config.javaRuntime != JavaRuntimeOption.JRE_25
            return Resolution(
                JavaRuntimeOption.JRE_25, required, overridden,
                "Versi ${config.selectedVersion} butuh Java 25, JRE 25 dipakai otomatis."
            )
        }
        if (config.autoJava) {
            val opt = optionForMajor(required)
            return Resolution(opt, required, false, "Auto: Java $required dipilih untuk ${config.selectedVersion}.")
        }
        val manual = config.javaRuntime
        val warn = if (manual.major < required) {
            "Peringatan: ${config.selectedVersion} butuh Java $required, tapi ${manual.label} dipilih manual."
        } else {
            "Manual: ${manual.label}."
        }
        return Resolution(manual, required, false, warn)
    }

    fun optionForMajor(major: Int): JavaRuntimeOption = when {
        major >= 25 -> JavaRuntimeOption.JRE_25
        major >= 21 -> JavaRuntimeOption.JRE_21
        major >= 17 -> JavaRuntimeOption.JRE_17
        else -> JavaRuntimeOption.JRE_8
    }

    fun requiredMajor(paths: AetherPaths, versionId: String): Int {
        readJavaMajor(paths, versionId)?.let { return it }
        val parent = parentOf(paths, versionId)
        if (parent != null) {
            readJavaMajor(paths, parent)?.let { return it }
        }
        return guessFromId(parent ?: versionId)
    }

    // Sengaja tidak memakai paths.getVersionJsonFile() karena fungsi itu membuat folder kosong.
    private fun jsonFile(paths: AetherPaths, id: String): File = File(File(paths.versionsDir, id), "$id.json")

    private fun readJson(paths: AetherPaths, id: String): JSONObject? {
        val f = jsonFile(paths, id)
        if (!f.exists()) return null
        return try {
            JSONObject(f.readText())
        } catch (_: Exception) {
            null
        }
    }

    private fun parentOf(paths: AetherPaths, id: String): String? =
        readJson(paths, id)?.optString("inheritsFrom", "")?.ifBlank { null }

    private fun readJavaMajor(paths: AetherPaths, id: String): Int? {
        val v = readJson(paths, id)?.optJSONObject("javaVersion")?.optInt("majorVersion", 0) ?: 0
        return if (v > 0) v else null
    }

    fun guessFromId(rawId: String): Int {
        val id = rawId.lowercase()

        Regex("""^(\d+)\.(\d+)(?:\.(\d+))?""").find(id)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val c = m.groupValues[3].toIntOrNull() ?: 0
            return when {
                a >= 26 -> 25
                a == 1 && b >= 26 -> 25
                a == 1 && (b > 20 || (b == 20 && c >= 5)) -> 21
                a == 1 && b >= 17 -> 17
                else -> 8
            }
        }
        Regex("""^(\d{2})w\d+""").find(id)?.let { m ->
            val y = m.groupValues[1].toInt()
            return when {
                y >= 26 -> 25
                y >= 24 -> 21
                y >= 21 -> 17
                else -> 8
            }
        }
        // ID profil loader, mis. "fabric-loader-0.16.9-1.21.1": ambil versi MC di ujungnya.
        Regex("""(\d+\.\d+(?:\.\d+)?)$""").find(id)?.let { m ->
            if (m.groupValues[1] != id) return guessFromId(m.groupValues[1])
        }
        return 21
    }
}
