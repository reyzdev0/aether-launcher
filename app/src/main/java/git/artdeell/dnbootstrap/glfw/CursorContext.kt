package git.artdeell.dnbootstrap.glfw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class CursorShape { ARROW, HAND, IBEAM }

/**
 * Konteks cursor Minecraft yang diteruskan dari shim GLFW.
 *
 * Minecraft baru (1.21.9+) memanggil glfwSetCursor sesuai konteks UI (tangan di atas tombol,
 * I-beam di kolom teks). Shim meneruskannya lewat GLFW.loadCursor / GLFW.useCursor. Bentuknya
 * ditebak dari hotspot gambar cursor, karena shim tidak mengirim jenis cursor standar.
 */
object CursorContext {
    var shape by mutableStateOf(CursorShape.ARROW)

    /** Diisi launcher saat keyboard virtual terbuka (mode input teks). */
    var textInputHint by mutableStateOf(false)

    @Volatile
    var logger: ((String) -> Unit)? = null

    fun classify(width: Int, height: Int, xhot: Int, yhot: Int): CursorShape {
        if (width <= 0 || height <= 0) return CursorShape.ARROW
        val fx = xhot.toFloat() / width
        val fy = yhot.toFloat() / height
        return when {
            fx in 0.30f..0.70f && fy in 0.30f..0.70f -> CursorShape.IBEAM
            fy <= 0.25f && fx in 0.20f..0.50f -> CursorShape.HAND
            else -> CursorShape.ARROW
        }
    }

    fun update(newShape: CursorShape, detail: String) {
        if (shape != newShape) {
            shape = newShape
            logger?.invoke("[Cursor] $newShape ($detail)")
        }
    }
}
