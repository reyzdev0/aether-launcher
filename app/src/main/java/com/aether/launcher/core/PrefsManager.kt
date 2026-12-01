package com.aether.launcher.core

import android.content.Context
import com.aether.launcher.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent storage manager for Aether Launcher settings, theme, accounts, and update announcements.
 */
class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("aether_launcher_prefs", Context.MODE_PRIVATE)

    data class SavedPreferences(
        val themePreset: LauncherThemePreset,
        val glassOpacity: Float,
        val config: LaunchConfig,
        val profiles: List<PlayerProfile>,
        val currentProfile: PlayerProfile,
        val lastSeenVersionCode: Int
    )

    fun loadAll(): SavedPreferences {
        val themeName = prefs.getString("theme_preset", LauncherThemePreset.AETHER_CYBER.name)
        val theme = LauncherThemePreset.entries.find { it.name == themeName } ?: LauncherThemePreset.AETHER_CYBER

        val glassOpacity = prefs.getFloat("glass_opacity", 0.85f)

        val selectedVersion = prefs.getString("selected_version", "1.21.4") ?: "1.21.4"
        val ramMb = prefs.getInt("ram_mb", 2048)

        val rendererName = prefs.getString("renderer", RendererBackend.LTW.name)
        val renderer = RendererBackend.entries.find { it.name == rendererName } ?: RendererBackend.LTW

        val runtimeName = prefs.getString("java_runtime", JavaRuntimeOption.JRE_21.name)
        val runtime = JavaRuntimeOption.entries.find { it.name == runtimeName } ?: JavaRuntimeOption.JRE_21

        val resScale = prefs.getFloat("res_scale", 0.85f)
        val jvmArgs = prefs.getString(
            "jvm_args",
            "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
        ) ?: "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"

        val profiles = loadProfiles()
        val activeUser = prefs.getString("active_username", null)
        val currentProfile = profiles.find { it.username == activeUser } ?: profiles.first()

        val lastSeenVersionCode = prefs.getInt("last_seen_version_code", 0)

        return SavedPreferences(
            themePreset = theme,
            glassOpacity = glassOpacity,
            config = LaunchConfig(
                selectedVersion = selectedVersion,
                ramAllocationMb = ramMb,
                renderer = renderer,
                javaRuntime = runtime,
                resolutionScale = resScale,
                jvmArgs = jvmArgs
            ),
            profiles = profiles,
            currentProfile = currentProfile,
            lastSeenVersionCode = lastSeenVersionCode
        )
    }

    fun saveTheme(preset: LauncherThemePreset) {
        prefs.edit().putString("theme_preset", preset.name).apply()
    }

    fun saveGlassOpacity(opacity: Float) {
        prefs.edit().putFloat("glass_opacity", opacity).apply()
    }

    fun saveConfig(config: LaunchConfig) {
        prefs.edit()
            .putString("selected_version", config.selectedVersion)
            .putInt("ram_mb", config.ramAllocationMb)
            .putString("renderer", config.renderer.name)
            .putString("java_runtime", config.javaRuntime.name)
            .putFloat("res_scale", config.resolutionScale)
            .putString("jvm_args", config.jvmArgs)
            .apply()
    }

    fun saveProfiles(profiles: List<PlayerProfile>, current: PlayerProfile) {
        val arr = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject()
            obj.put("username", p.username)
            obj.put("type", p.accountType.name)
            obj.put("uuid", p.uuid)
            obj.put("token", p.accessToken)
            arr.put(obj)
        }
        prefs.edit()
            .putString("profiles_json", arr.toString())
            .putString("active_username", current.username)
            .apply()
    }

    fun markUpdateSeen(versionCode: Int) {
        prefs.edit().putInt("last_seen_version_code", versionCode).apply()
    }

    private fun loadProfiles(): List<PlayerProfile> {
        val raw = prefs.getString("profiles_json", null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                val list = mutableListOf<PlayerProfile>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val typeName = obj.optString("type", AccountType.OFFLINE.name)
                    val accType = AccountType.entries.find { it.name == typeName } ?: AccountType.OFFLINE
                    list.add(
                        PlayerProfile(
                            username = obj.getString("username"),
                            accountType = accType,
                            uuid = obj.optString("uuid", "00000000-0000-0000-0000-000000000000"),
                            accessToken = obj.optString("token", "0")
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
            }
        }
        return listOf(
            PlayerProfile("AetherPlayer", AccountType.OFFLINE),
            PlayerProfile("Steve_MC", AccountType.MICROSOFT)
        )
    }
}
