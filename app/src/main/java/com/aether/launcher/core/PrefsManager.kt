package com.aether.launcher.core

import android.content.Context
import com.aether.launcher.model.*
import org.json.JSONArray
import org.json.JSONObject

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("aether_launcher_prefs", Context.MODE_PRIVATE)

    data class SavedPreferences(
        val themePreset: LauncherThemePreset,
        val glassOpacity: Float,
        val config: LaunchConfig,
        val controls: ControlsSettings,
        val profiles: List<PlayerProfile>,
        val currentProfile: PlayerProfile,
        val lastSeenVersionCode: Int
    )

    fun loadAll(): SavedPreferences {
        val themeName = prefs.getString("theme_preset", LauncherThemePreset.CRIMSON_CORE.name)
        val theme = LauncherThemePreset.entries.find { it.name == themeName } ?: LauncherThemePreset.CRIMSON_CORE

        val glassOpacity = prefs.getFloat("glass_opacity", 0.85f)

        val selectedVersion = prefs.getString("selected_version", "1.21.10") ?: "1.21.10"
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
            controls = loadControls(),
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

    fun saveControls(controls: ControlsSettings) {
        val arr = JSONArray()
        controls.buttons.forEach { btn ->
            val obj = JSONObject()
            obj.put("id", btn.id)
            obj.put("label", btn.label)
            obj.put("keyCode", btn.keyCode)
            obj.put("x", btn.xFraction.toDouble())
            obj.put("y", btn.yFraction.toDouble())
            obj.put("size", btn.sizeDp.toDouble())
            obj.put("toggle", btn.isToggle)
            arr.put(obj)
        }
        prefs.edit()
            .putBoolean("ctrl_mouse_enabled", controls.virtualMouseEnabled)
            .putBoolean("ctrl_buttons_enabled", controls.virtualControlsEnabled)
            .putBoolean("ctrl_gestures_enabled", controls.touchGesturesEnabled)
            .putString("ctrl_cursor_style", controls.mouseCursorStyle.name)
            .putFloat("ctrl_mouse_sens", controls.mouseSensitivity)
            .putFloat("ctrl_btn_opacity", controls.buttonOpacity)
            .putFloat("ctrl_btn_scale", controls.buttonScale)
            .putString("ctrl_buttons_json", arr.toString())
            .apply()
    }

    private fun loadControls(): ControlsSettings {
        val mouseEnabled = prefs.getBoolean("ctrl_mouse_enabled", true)
        val buttonsEnabled = prefs.getBoolean("ctrl_buttons_enabled", true)
        val gesturesEnabled = prefs.getBoolean("ctrl_gestures_enabled", true)
        val cursorName = prefs.getString("ctrl_cursor_style", MouseCursorStyle.CLASSIC_ARROW.name)
        val cursorStyle = MouseCursorStyle.entries.find { it.name == cursorName } ?: MouseCursorStyle.CLASSIC_ARROW
        val mouseSens = prefs.getFloat("ctrl_mouse_sens", 1.2f)
        val btnOpacity = prefs.getFloat("ctrl_btn_opacity", 0.72f)
        val btnScale = prefs.getFloat("ctrl_btn_scale", 1.0f)

        val rawJson = prefs.getString("ctrl_buttons_json", null)
        val buttons = if (!rawJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawJson)
                val list = mutableListOf<VirtualControlButton>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        VirtualControlButton(
                            id = o.getString("id"),
                            label = o.getString("label"),
                            keyCode = o.getString("keyCode"),
                            xFraction = o.getDouble("x").toFloat(),
                            yFraction = o.getDouble("y").toFloat(),
                            sizeDp = o.optDouble("size", 46.0).toFloat(),
                            isToggle = o.optBoolean("toggle", false)
                        )
                    )
                }
                list.ifEmpty { defaultControlButtons() }
            } catch (_: Exception) {
                defaultControlButtons()
            }
        } else {
            defaultControlButtons()
        }

        return ControlsSettings(
            virtualMouseEnabled = mouseEnabled,
            virtualControlsEnabled = buttonsEnabled,
            touchGesturesEnabled = gesturesEnabled,
            mouseCursorStyle = cursorStyle,
            mouseSensitivity = mouseSens,
            buttonOpacity = btnOpacity,
            buttonScale = btnScale,
            buttons = buttons
        )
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
