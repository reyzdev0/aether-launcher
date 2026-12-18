package com.aether.launcher.core

import com.aether.launcher.model.VirtualControlButton
import com.aether.launcher.model.defaultControlButtons
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Layout kontrol virtual. Format file .json:
 * { "format": "aether-controls", "version": 1, "name": "...", "buttons": [ {id,label,keyCode,x,y,size,toggle} ] }
 */
object ControlLayouts {

    const val FORMAT = "aether-controls"

    data class Layout(val name: String, val buttons: List<VirtualControlButton>)

    data class ParseResult(val layout: Layout, val skipped: Int)

    // ---------------------------------------------------------------- Preset

    val PRESET_NAMES = listOf("Default", "Pemula", "Pro")

    fun preset(name: String): Layout = when (name) {
        "Pemula" -> Layout("Pemula", beginnerButtons())
        "Pro" -> Layout("Pro", proButtons())
        else -> Layout("Default", defaultControlButtons())
    }

    /** Sedikit tombol, ukuran besar, tanpa hotbar 1-9 (hotbar pakai scroll/ketuk langsung). */
    private fun beginnerButtons(): List<VirtualControlButton> = listOf(
        VirtualControlButton("btn_w", "W", "KEY_W", 0.12f, 0.50f, 58f),
        VirtualControlButton("btn_a", "A", "KEY_A", 0.04f, 0.70f, 58f),
        VirtualControlButton("btn_s", "S", "KEY_S", 0.12f, 0.70f, 58f),
        VirtualControlButton("btn_d", "D", "KEY_D", 0.20f, 0.70f, 58f),
        VirtualControlButton("btn_shift", "SHF", "KEY_LEFTSHIFT", 0.04f, 0.50f, 50f, isToggle = true),
        VirtualControlButton("btn_jump", "SPC", "KEY_SPACE", 0.84f, 0.72f, 66f),
        VirtualControlButton("btn_lmb", "ATK", "MOUSE_LEFT", 0.85f, 0.48f, 62f),
        VirtualControlButton("btn_rmb", "USE", "MOUSE_RIGHT", 0.72f, 0.58f, 58f),
        VirtualControlButton("btn_inv", "E", "KEY_E", 0.72f, 0.80f, 50f),
        VirtualControlButton("btn_esc", "ESC", "KEY_ESCAPE", 0.03f, 0.06f, 46f),
        VirtualControlButton("btn_chat", "T", "KEY_T", 0.11f, 0.06f, 46f),
        VirtualControlButton("btn_mouse_toggle", "MSE", "TOGGLE_MOUSE", 0.82f, 0.06f, 46f),
        VirtualControlButton("btn_kbd", "A-Z", "TOGGLE_KEYBOARD", 0.90f, 0.06f, 46f)
    )

    /** Tombol kecil dan lengkap: default + F3/F1/F11, drop, hotbar rapat. */
    private fun proButtons(): List<VirtualControlButton> = defaultControlButtons().map {
        it.copy(sizeDp = (it.sizeDp * 0.88f).coerceAtLeast(30f))
    } + listOf(
        VirtualControlButton("btn_f3", "F3", "KEY_F3", 0.31f, 0.06f, 34f),
        VirtualControlButton("btn_f1", "F1", "KEY_F1", 0.37f, 0.06f, 34f),
        VirtualControlButton("btn_f11", "F11", "KEY_F11", 0.43f, 0.06f, 34f),
        VirtualControlButton("btn_f", "F", "KEY_F", 0.62f, 0.78f, 36f),
        VirtualControlButton("btn_r", "R", "KEY_R", 0.62f, 0.66f, 36f)
    )

    // ---------------------------------------------------------------- JSON

    fun toJson(layout: Layout): String {
        val arr = JSONArray()
        layout.buttons.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("label", b.label)
                    .put("keyCode", b.keyCode)
                    .put("x", b.xFraction.toDouble())
                    .put("y", b.yFraction.toDouble())
                    .put("size", b.sizeDp.toDouble())
                    .put("toggle", b.isToggle)
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("name", layout.name)
            .put("buttons", arr)
            .toString(2)
    }

    /** Menerima objek berformat Aether atau langsung array tombol. Tombol rusak dilewati. */
    fun fromJson(text: String, fallbackName: String): ParseResult {
        val trimmed = text.trim()
        val name: String
        val arr: JSONArray
        if (trimmed.startsWith("[")) {
            name = fallbackName
            arr = JSONArray(trimmed)
        } else {
            val o = JSONObject(trimmed)
            val fmt = o.optString("format", FORMAT)
            if (fmt != FORMAT) throw IllegalArgumentException("Format layout tidak dikenal: $fmt")
            name = o.optString("name", fallbackName).ifBlank { fallbackName }
            arr = o.optJSONArray("buttons") ?: throw IllegalArgumentException("Daftar buttons tidak ada.")
        }
        if (arr.length() > 100) throw IllegalArgumentException("Terlalu banyak tombol (maks 100).")

        val list = ArrayList<VirtualControlButton>()
        var skipped = 0
        val usedIds = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                skipped++
                continue
            }
            val id = o.optString("id", "").ifBlank { "btn_custom_$i" }
            val label = o.optString("label", "")
            val key = o.optString("keyCode", "")
            if (label.isBlank() || key.isBlank() || !usedIds.add(id)) {
                skipped++
                continue
            }
            list.add(
                VirtualControlButton(
                    id = id,
                    label = label.take(5),
                    keyCode = key,
                    xFraction = o.optDouble("x", 0.5).toFloat().coerceIn(0f, 0.94f),
                    yFraction = o.optDouble("y", 0.5).toFloat().coerceIn(0f, 0.90f),
                    sizeDp = o.optDouble("size", 46.0).toFloat().coerceIn(24f, 120f),
                    isToggle = o.optBoolean("toggle", false)
                )
            )
        }
        if (list.isEmpty()) throw IllegalArgumentException("Layout kosong atau semua tombolnya tidak valid.")
        return ParseResult(Layout(name.take(40), list), skipped)
    }

    // ---------------------------------------------------------------- Penyimpanan

    /** Perpustakaan layout (global) + layout milik tiap instance, semuanya file .json. */
    class Store(paths: AetherPaths) {
        private val libraryDir = File(paths.controlsDir, "library")
        private val instanceDir = File(paths.controlsDir, "instances")

        private fun safe(name: String) = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60).ifBlank { "layout" }

        fun listLibrary(): List<Layout> {
            val files = libraryDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
            return files.sortedBy { it.name }.mapNotNull { f ->
                try {
                    fromJson(f.readText(), f.nameWithoutExtension).layout
                } catch (_: Exception) {
                    null
                }
            }
        }

        fun saveLibrary(layout: Layout) {
            libraryDir.mkdirs()
            File(libraryDir, safe(layout.name) + ".json").writeText(toJson(layout))
        }

        fun deleteLibrary(name: String) {
            File(libraryDir, safe(name) + ".json").delete()
        }

        fun loadForInstance(instanceId: String): Layout? {
            val f = File(instanceDir, safe(instanceId) + ".json")
            if (!f.exists()) return null
            return try {
                fromJson(f.readText(), instanceId).layout
            } catch (_: Exception) {
                null
            }
        }

        fun saveForInstance(instanceId: String, layout: Layout) {
            instanceDir.mkdirs()
            File(instanceDir, safe(instanceId) + ".json").writeText(toJson(layout))
        }

        fun clearForInstance(instanceId: String) {
            File(instanceDir, safe(instanceId) + ".json").delete()
        }
    }
}
