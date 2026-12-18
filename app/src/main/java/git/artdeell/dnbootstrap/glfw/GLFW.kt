package git.artdeell.dnbootstrap.glfw

import android.view.Surface
import java.nio.ByteBuffer

object GLFW {
    @Volatile
    var isGrabbed: Boolean = false

    @Volatile
    var clipboardText: String = ""

    @JvmStatic
    external fun initialize(): Boolean

    @JvmStatic
    external fun nativeSurfaceCreated(surface: Surface)

    @JvmStatic
    external fun nativeSurfaceUpdated()

    @JvmStatic
    external fun nativeSurfaceDestroyed()

    @JvmStatic
    external fun sendMousePosition0(x: Double, y: Double)

    @JvmStatic
    external fun sendKeyEvent(key: Int, scancode: Int, action: Int, mods: Int)

    @JvmStatic
    external fun sendRawKeyEvent(key: Int, scancode: Int, action: Int, mods: Int)

    @JvmStatic
    external fun sendMouseEvent(button: Int, action: Int, mods: Int)

    @JvmStatic
    external fun sendBulkUnicodeEvent(text: String)

    @JvmStatic
    external fun sendScrollEvent(xoffset: Double, yoffset: Double)

    @JvmStatic
    external fun nativeSetWindowAttribs(width: Int, height: Int)

    @JvmStatic
    external fun nativeNotifyGamepadConnected(index: Int)

    // 8 Exact Static Callbacks invoked by MojoLauncher's libglfw.so during GLFW_initialize:
    @JvmStatic
    fun receiveGrabState(grabbed: Boolean) {
        isGrabbed = grabbed
    }

    @JvmStatic
    fun receiveCursorPos(x: Double, y: Double) {
        // Optional sync callback from GLFW
    }

    @JvmStatic
    fun loadCursor(buffer: ByteBuffer?, width: Int, height: Int, xhot: Int, yhot: Int): GLFWCursor {
        return GLFWCursor(width, height, xhot, yhot, CursorContext.classify(width, height, xhot, yhot))
    }

    @JvmStatic
    fun useCursor(cursor: GLFWCursor?) {
        // Layar sentuh tidak punya cursor sistem; bentuknya dipakai untuk menggambar cursor virtual.
        if (cursor == null) {
            CursorContext.update(CursorShape.ARROW, "default")
        } else {
            CursorContext.update(cursor.shape, "${cursor.width}x${cursor.height} hot=${cursor.xhot},${cursor.yhot}")
        }
    }

    @JvmStatic
    fun getClipboardString(): String {
        return clipboardText
    }

    @JvmStatic
    fun setClipboardString(text: String?) {
        clipboardText = text ?: ""
    }

    @JvmStatic
    fun enableDirectGamepad(buttonBuffer: ByteBuffer?, axisBuffer: ByteBuffer?) {
        // Direct gamepad buffer binding (optional)
    }

    @JvmStatic
    fun receiveInit() {
        // Called by libglfw.so when GLFW_initialize succeeds
    }
}
