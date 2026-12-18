package com.aether.launcher.core

import org.json.JSONObject
import java.io.File
import java.util.Calendar

/**
 * Pencatat waktu main per instance. Data disimpan di playtime.json:
 * { "<instanceId>": { "2026-12-18": <milidetik>, ... } }
 *
 * Aman dipakai lintas proses: proses game menulis, proses launcher membaca (tulis via file sementara + rename).
 */
class PlaytimeTracker(private val paths: AetherPaths) {

    private val file: File get() = File(paths.rootDir, "playtime.json")

    private var sessionInstance: String? = null
    private var lastMarkMs: Long = 0L
    private var paused = false

    @Synchronized
    fun startSession(instanceId: String) {
        endSession()
        sessionInstance = instanceId
        paused = false
        lastMarkMs = System.currentTimeMillis()
    }

    /** Saat aplikasi di background waktu tidak dihitung. */
    @Synchronized
    fun setPaused(value: Boolean) {
        if (value == paused) return
        if (value) checkpoint()
        paused = value
        if (!value) lastMarkMs = System.currentTimeMillis()
    }

    /** Dipanggil berkala (mis. tiap 30 detik) supaya data tidak hilang kalau proses game dimatikan paksa. */
    @Synchronized
    fun checkpoint() {
        val id = sessionInstance ?: return
        if (paused) return
        val now = System.currentTimeMillis()
        if (now > lastMarkMs) addInterval(id, lastMarkMs, now)
        lastMarkMs = now
    }

    @Synchronized
    fun endSession() {
        checkpoint()
        sessionInstance = null
    }

    private fun addInterval(instanceId: String, fromMs: Long, toMs: Long) {
        val root = readRoot()
        val inst = root.optJSONObject(instanceId) ?: JSONObject().also { root.put(instanceId, it) }

        var cursor = fromMs
        while (cursor < toMs) {
            val cal = Calendar.getInstance().apply { timeInMillis = cursor }
            val dayKey = dayKey(cal)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_MONTH, 1)
            val segmentEnd = minOf(toMs, cal.timeInMillis)
            inst.put(dayKey, inst.optLong(dayKey, 0L) + (segmentEnd - cursor))
            cursor = segmentEnd
        }
        writeRoot(root)
    }

    /**
     * Total milidetik per hari untuk minggu ini, urutan Senin..Minggu.
     * [instanceId] null = jumlahkan semua instance.
     */
    fun weekTotalsMs(instanceId: String?): List<Long> {
        val root = readRoot()
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val result = ArrayList<Long>(7)
        for (i in 0 until 7) {
            val key = dayKey(cal)
            var sum = 0L
            val ids = if (instanceId != null) listOf(instanceId) else root.keys().asSequence().toList()
            for (id in ids) {
                sum += root.optJSONObject(id)?.optLong(key, 0L) ?: 0L
            }
            result.add(sum)
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return result
    }

    /** 0 = Senin ... 6 = Minggu. */
    fun todayIndex(): Int {
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) // Minggu = 1
        return (dow + 5) % 7
    }

    private fun dayKey(cal: Calendar): String =
        String.format("%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    private fun readRoot(): JSONObject {
        return try {
            if (file.exists()) JSONObject(file.readText()) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun writeRoot(root: JSONObject) {
        try {
            paths.rootDir.mkdirs()
            val tmp = File(file.parentFile, "playtime.json.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }
}
