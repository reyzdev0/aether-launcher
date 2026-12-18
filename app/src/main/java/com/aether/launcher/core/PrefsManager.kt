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
        val themeName = prefs.getString("theme_preset", LauncherThemePreset.AETHER_SLATE.name)
        val theme = LauncherThemePreset.entries.find { it.name == themeName } ?: LauncherThemePreset.AETHER_SLATE

        val glassOpacity = prefs.getFloat("glass_opacity", 0.85f)

        val selectedVersion = prefs.getString("selected_version", "1.21.10") ?: "1.21.10"
        val ramMb = prefs.getInt("ram_mb", 2048)

        val rendererName = prefs.getString("renderer", RendererBackend.LTW.name)
        val renderer = RendererBackend.entries.find { it.name == rendererName } ?: RendererBackend.LTW

        val runtimeName = prefs.getString("java_runtime", JavaRuntimeOption.JRE_21.name)
        val runtime = JavaRuntimeOption.entries.find { it.name == runtimeName } ?: JavaRuntimeOption.JRE_21

        val autoJava = prefs.getBoolean("auto_java", true)
        val resScale = prefs.getFloat("res_scale", 0.85f)
        val jvmArgs = prefs.getString(
            "jvm_args",
            "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
        ) ?: "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"

        val profiles = loadProfiles()
        val activeKey = prefs.getString("active_key", null)
        val activeUser = prefs.getString("active_username", null)
        val currentProfile = profiles.find { it.key == activeKey }
            ?: profiles.find { it.username == activeUser }
            ?: profiles.first()
        val lastSeenVersionCode = prefs.getInt("last_seen_version_code", 0)

        return SavedPreferences(
            themePreset = theme,
            glassOpacity = glassOpacity,
            config = LaunchConfig(
                selectedVersion = selectedVersion,
                ramAllocationMb = ramMb,
                renderer = renderer,
                javaRuntime = runtime,
                autoJava = autoJava,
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
            .putBoolean("auto_java", config.autoJava)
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
            .putBoolean("ctrl_dynamic_cursor", controls.dynamicCursor)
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
        val dynamicCursor = prefs.getBoolean("ctrl_dynamic_cursor", true)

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
            dynamicCursor = dynamicCursor,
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
            obj.put("refresh", p.refreshToken)
            obj.put("client", p.clientToken)
            obj.put("expires", p.expiresAtMs)
            obj.put("skin", p.skinUrl ?: "")
            obj.put("cape", p.capeUrl ?: "")
            arr.put(obj)
        }
        prefs.edit()
            .putString("profiles_json", arr.toString())
            .putString("active_username", current.username)
            .putString("active_key", current.key)
            .apply()
    }

    // ---- Data launch yang dikirim lewat Intent supaya proses :game tidak membaca prefs basi ----

    private fun profileToJson(p: PlayerProfile): JSONObject = JSONObject()
        .put("name", p.username).put("type", p.accountType.name).put("uuid", p.uuid)
        .put("token", p.accessToken).put("refresh", p.refreshToken).put("client", p.clientToken)
        .put("expires", p.expiresAtMs).put("skin", p.skinUrl ?: "").put("cape", p.capeUrl ?: "")

    private fun profileFromJson(o: JSONObject): PlayerProfile = PlayerProfile(
        username = o.getString("name"),
        accountType = try { AccountType.valueOf(o.getString("type")) } catch (_: Exception) { AccountType.OFFLINE },
        uuid = o.optString("uuid", "00000000-0000-0000-0000-000000000000"),
        accessToken = o.optString("token", "0"),
        refreshToken = o.optString("refresh", ""),
        clientToken = o.optString("client", ""),
        expiresAtMs = o.optLong("expires", 0L),
        skinUrl = o.optString("skin", "").ifBlank { null },
        capeUrl = o.optString("cape", "").ifBlank { null }
    )

    fun encodeLaunch(config: LaunchConfig, profile: PlayerProfile): String = JSONObject()
        .put("version", config.selectedVersion)
        .put("ram", config.ramAllocationMb)
        .put("renderer", config.renderer.name)
        .put("runtime", config.javaRuntime.name)
        .put("autoJava", config.autoJava)
        .put("scale", config.resolutionScale.toDouble())
        .put("jvm", config.jvmArgs)
        .put("profile", profileToJson(profile))
        .toString()

    fun decodeLaunch(raw: String?): Pair<LaunchConfig, PlayerProfile>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            val base = LaunchConfig()
            val config = base.copy(
                selectedVersion = o.getString("version"),
                ramAllocationMb = o.optInt("ram", base.ramAllocationMb),
                renderer = try { RendererBackend.valueOf(o.getString("renderer")) } catch (_: Exception) { base.renderer },
                javaRuntime = try { JavaRuntimeOption.valueOf(o.getString("runtime")) } catch (_: Exception) { base.javaRuntime },
                autoJava = o.optBoolean("autoJava", true),
                resolutionScale = o.optDouble("scale", base.resolutionScale.toDouble()).toFloat(),
                jvmArgs = o.optString("jvm", base.jvmArgs)
            )
            Pair(config, profileFromJson(o.getJSONObject("profile")))
        } catch (_: Exception) {
            null
        }
    }

    // ---- Pengaturan bebas (string) untuk fitur modular: Client ID Microsoft, URL server share, dll ----

    fun getSetting(key: String, default: String = ""): String = prefs.getString("s_$key", default) ?: default

    fun putSetting(key: String, value: String) {
        prefs.edit().putString("s_$key", value).apply()
    }

    // ---- Posisi floating button di dalam game ----

    fun loadFloatButton(): Pair<Float, Float> =
        Pair(prefs.getFloat("float_x", 0.93f), prefs.getFloat("float_y", 0.30f))

    fun saveFloatButton(x: Float, y: Float) {
        prefs.edit().putFloat("float_x", x).putFloat("float_y", y).apply()
    }

    // ---- Daftar server ----

    fun loadServers(): List<ServerEntry> {
        val raw = prefs.getString("servers_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ServerEntry(o.getString("id"), o.getString("name"), o.getString("host"), o.optInt("port", 25565))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveServers(list: List<ServerEntry>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().put("id", s.id).put("name", s.name).put("host", s.host).put("port", s.port))
        }
        prefs.edit().putString("servers_json", arr.toString()).apply()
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
                            accessToken = obj.optString("token", "0"),
                            refreshToken = obj.optString("refresh", ""),
                            clientToken = obj.optString("client", ""),
                            expiresAtMs = obj.optLong("expires", 0L),
                            skinUrl = obj.optString("skin", "").ifBlank { null },
                            capeUrl = obj.optString("cape", "").ifBlank { null }
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
            }
        }
        return listOf(PlayerProfile("AetherPlayer", AccountType.OFFLINE))
    }
}
