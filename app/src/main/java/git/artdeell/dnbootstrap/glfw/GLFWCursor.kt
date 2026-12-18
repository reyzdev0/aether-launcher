package git.artdeell.dnbootstrap.glfw

// @JvmOverloads menjaga konstruktor (IIII) lama tetap ada kalau shim native memakainya.
class GLFWCursor @JvmOverloads constructor(
    val width: Int = 0,
    val height: Int = 0,
    val xhot: Int = 0,
    val yhot: Int = 0,
    val shape: CursorShape = CursorShape.ARROW
)
