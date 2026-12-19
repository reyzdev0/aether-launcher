package com.aether.launcher.game

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aether.launcher.core.AetherPaths
import com.aether.launcher.core.ControlLayouts
import com.aether.launcher.core.CrashReporter
import com.aether.launcher.core.PlaytimeTracker
import git.artdeell.dnbootstrap.glfw.CursorContext
import git.artdeell.dnbootstrap.glfw.CursorShape
import git.artdeell.dnbootstrap.glfw.GLFW
import com.aether.launcher.core.NativeRendererManager
import com.aether.launcher.jni.AetherNativeBridge
import com.aether.launcher.core.PrefsManager
import com.aether.launcher.core.RuntimeBridge
import com.aether.launcher.model.*
import com.aether.launcher.ui.theme.AetherLauncherTheme
import com.aether.launcher.ui.theme.TextPrimary
import com.aether.launcher.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlin.math.roundToInt

class GameActivity : ComponentActivity() {
    private var gameProcess: Process? = null
    private var playtime: PlaytimeTracker? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val paths = AetherPaths(applicationContext)
        CrashReporter.installJavaHandler(paths)
        val prefs = PrefsManager(applicationContext)
        val saved = prefs.loadAll()

        // Launcher mengirim config + akun lewat Intent supaya proses :game tidak membaca prefs yang basi.
        val launch = prefs.decodeLaunch(intent.getStringExtra("launch_json"))
        val config = launch?.first ?: saved.config
        val activeProfile = launch?.second ?: saved.currentProfile
        val layoutStore = ControlLayouts.Store(paths)
        val instanceLayout = layoutStore.loadForInstance(config.selectedVersion)
        val tracker = PlaytimeTracker(paths)
        playtime = tracker

        setContent {
            AetherLauncherTheme(preset = saved.themePreset) {
                GameRuntimeScreen(
                    paths = paths,
                    prefs = prefs,
                    initialConfig = config,
                    initialControls = saved.controls.copy(buttons = instanceLayout?.buttons ?: saved.controls.buttons),
                    globalButtons = saved.controls.buttons,
                    layoutStore = layoutStore,
                    initialLayoutName = instanceLayout?.name,
                    playtime = tracker,
                    profile = activeProfile,
                    onProcessStarted = { proc -> gameProcess = proc },
                    onExitGame = {
                        try {
                            gameProcess?.destroy()
                        } catch (_: Exception) {
                        }
                        finish()
                    }
                )
            }
        }
    }

    override fun onPause() {
        playtime?.setPaused(true)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        playtime?.setPaused(false)
    }

    override fun onDestroy() {
        try {
            gameProcess?.destroyForcibly()
        } catch (_: Exception) {
        }
        playtime?.endSession()
        super.onDestroy()
    }
}

@Composable
private fun GameRuntimeScreen(
    paths: AetherPaths,
    prefs: PrefsManager,
    initialConfig: LaunchConfig,
    initialControls: ControlsSettings,
    globalButtons: List<VirtualControlButton>,
    layoutStore: ControlLayouts.Store,
    initialLayoutName: String?,
    playtime: PlaytimeTracker,
    profile: PlayerProfile,
    onProcessStarted: (Process) -> Unit,
    onExitGame: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var controls by remember { mutableStateOf(initialControls) }
    var screenSize by remember { mutableStateOf(IntSize(1280, 720)) }
    var cursorPos by remember { mutableStateOf(Offset(640f, 360f)) }
    var mouseActive by remember { mutableStateOf(initialControls.virtualMouseEnabled) }
    var controlsVisible by remember { mutableStateOf(initialControls.virtualControlsEnabled) }
    var showFullKeyboard by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var showConsoleOverlay by remember { mutableStateOf(true) }
    var editLayoutMode by remember { mutableStateOf(false) }
    var layoutName by remember { mutableStateOf(initialLayoutName) }
    var libraryNames by remember { mutableStateOf(layoutStore.listLibrary().map { it.name }) }
    val instanceId = initialConfig.selectedVersion
    var surfaceViewRef by remember { mutableStateOf<SurfaceView?>(null) }
    var surfaceScale by remember {
        mutableStateOf(prefs.getSetting("surface_scale", "1.0").toFloatOrNull()?.coerceIn(0.4f, 1f) ?: 1f)
    }
    val floatPos = remember { prefs.loadFloatButton() }
    val toggledKeys = remember { mutableStateMapOf<String, Boolean>() }
    val pressedKeys = remember { mutableStateMapOf<String, Boolean>() }
    val gameLogs = remember { mutableStateListOf<String>() }
    var surfaceReady by remember { mutableStateOf(false) }
    var processExitCode by remember { mutableStateOf<Int?>(null) }

    val bootLogFile = remember {
        paths.logsDir.mkdirs()
        File(paths.logsDir, "last_game_boot.log")
    }

    fun pushLog(msg: String) {
        if (gameLogs.size > 120) gameLogs.removeAt(0)
        gameLogs.add(msg)
        try {
            bootLogFile.appendText(msg + "\n")
        } catch (_: Exception) {
        }
    }

    /** Simpan kontrol. Layout tombol disimpan per instance, bukan ke layout global. */
    fun persistControls(updated: ControlsSettings, buttonsChanged: Boolean) {
        prefs.saveControls(updated.copy(buttons = globalButtons))
        if (buttonsChanged) {
            layoutStore.saveForInstance(instanceId, ControlLayouts.Layout(layoutName ?: "Custom", updated.buttons))
            if (layoutName == null) layoutName = "Custom"
        }
    }

    fun applyLayout(layout: ControlLayouts.Layout) {
        layoutName = layout.name
        controls = controls.copy(buttons = layout.buttons)
        layoutStore.saveForInstance(instanceId, layout)
        pushLog("[Controls] Layout ${layout.name} dipakai untuk $instanceId")
    }

    fun applySurfaceScale(scale: Float) {
        val view = surfaceViewRef ?: return
        val dm = view.resources.displayMetrics
        if (scale >= 0.99f) {
            view.holder.setSizeFromLayout()
        } else {
            view.holder.setFixedSize(
                (dm.widthPixels * scale).toInt().coerceAtLeast(320),
                (dm.heightPixels * scale).toInt().coerceAtLeast(180)
            )
        }
    }

    // Koordinat cursor dikirim dalam koordinat window game (sudah dikalikan skala resolusi).
    fun sendCursor(pos: Offset) {
        if (AetherNativeBridge.isNativeLoaded) {
            AetherNativeBridge.nativeSendCursorPos((pos.x * surfaceScale).toDouble(), (pos.y * surfaceScale).toDouble())
        }
    }

    fun dispatchKeyInput(keyCode: String, isDown: Boolean) {
        when (keyCode) {
            "TOGGLE_MOUSE" -> {
                if (isDown) {
                    mouseActive = !mouseActive
                    pushLog("[Input] Virtual Mouse: ${if (mouseActive) "ON" else "OFF"}")
                }
            }
            "TOGGLE_KEYBOARD" -> {
                if (isDown) {
                    showFullKeyboard = !showFullKeyboard
                }
            }
            "MOUSE_LEFT" -> {
                pressedKeys[keyCode] = isDown
                if (AetherNativeBridge.isNativeLoaded) {
                    AetherNativeBridge.nativeSendMouseButton(0, isDown)
                }
            }
            "MOUSE_RIGHT" -> {
                pressedKeys[keyCode] = isDown
                if (AetherNativeBridge.isNativeLoaded) {
                    AetherNativeBridge.nativeSendMouseButton(1, isDown)
                }
            }
            else -> {
                pressedKeys[keyCode] = isDown
                val glfwCode = AetherNativeBridge.mapKeyNameToGlfw(keyCode)
                if (AetherNativeBridge.isNativeLoaded && glfwCode > 0) {
                    AetherNativeBridge.nativeSendKeyEvent(glfwCode, glfwCode, isDown)
                }
            }
        }
    }

    // Checkpoint playtime berkala supaya data aman kalau proses game dimatikan paksa.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            playtime.checkpoint()
        }
    }

    // Konteks cursor dari Minecraft (lewat shim GLFW) + mode input teks.
    LaunchedEffect(Unit) {
        CursorContext.logger = { msg -> scope.launch(Dispatchers.Main) { pushLog(msg) } }
    }
    LaunchedEffect(showFullKeyboard) {
        CursorContext.textInputHint = showFullKeyboard
    }
    DisposableEffect(Unit) {
        onDispose {
            CursorContext.logger = null
            CursorContext.textInputHint = false
        }
    }

    // Boot In-Process JNI JVM + OpenGL Renderer + GLFW Bridge once SurfaceView is ready
    LaunchedEffect(surfaceReady) {
        if (!surfaceReady) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                bootLogFile.writeText("=== AETHER GAME BOOT SESSION ===\n")
                if (AetherNativeBridge.isNativeLoaded) {
                    AetherNativeBridge.nativeInitLogFile(bootLogFile.absolutePath)
                    AetherNativeBridge.nativeChdir(paths.minecraftDir.absolutePath)
                    AetherNativeBridge.nativeRegisterCallback(object : AetherNativeBridge.NativeLogCallback {
                        override fun onNativeLog(message: String) {
                            scope.launch(Dispatchers.Main) { pushLog(message) }
                        }
                    })
                }

                val spec = RuntimeBridge.buildEnvironment(paths, initialConfig, profile)
                val runtimeDir = paths.getRuntimeDir(spec.runtime)
                val libJli = File(runtimeDir, "lib/jli/libjli.so").takeIf { it.exists() }
                    ?: File(runtimeDir, "lib/libjli.so")
                val javaBin = File(runtimeDir, "bin/java")

                pushLog("=== AETHER IN-GAME JNI RUNTIME (${initialConfig.selectedVersion}) ===")
                spec.notes.forEach { pushLog("[Runtime] $it") }
                pushLog("[Renderer] ${initialConfig.renderer.fullName} (${initialConfig.renderer.soName})")
                pushLog("[NativeJNI] Bridge Loaded: ${AetherNativeBridge.isNativeLoaded}")

                val nativeMgr = NativeRendererManager(paths)
                val bundle = nativeMgr.ensureNativeLibrariesReady(initialConfig.renderer) { msg ->
                    scope.launch(Dispatchers.Main) { pushLog(msg) }
                }

                if (AetherNativeBridge.isNativeLoaded) {
                    spec.envVars.forEach { (k, v) ->
                        AetherNativeBridge.nativeSetEnv(k, v)
                    }
                    AetherNativeBridge.nativeSetEnv("AETHER_NATIVE_DIR", nativeMgr.nativeDir.absolutePath)

                    // Preload common C++ / shader dependencies if present in internal nativeDir
                    listOf("libc++_shared.so", "libbytehook.so", "libshaderc.so", "libspirv-cross-c-shared.so").forEach { depName ->
                        val depFile = File(nativeMgr.nativeDir, depName)
                        if (depFile.exists()) {
                            try { System.load(depFile.absolutePath) } catch (_: Throwable) {}
                        }
                    }

                    AetherNativeBridge.nativeLoadRendererAndGlfw(
                        rendererPath = bundle.rendererSo.absolutePath,
                        glfwShimPath = bundle.glfwShimSo.absolutePath
                    )
                }

                if (!AetherNativeBridge.isNativeLoaded) {
                    pushLog("[Error] libaether_jni.so failed to load on this device.")
                    return@withContext
                }
                if (!libJli.exists()) {
                    pushLog("[Error] libjli.so not found in ${runtimeDir.absolutePath}. Please re-download JRE in Settings.")
                    return@withContext
                }

                // Guard against legacy Desktop Linux glibc JRE (libdl.so.2)
                val jliHeaderScan = String(libJli.readBytes(), Charsets.ISO_8859_1)
                if (jliHeaderScan.contains("libdl.so.2") || jliHeaderScan.contains("libc.so.6")) {
                    pushLog("[Error] Installed ${spec.runtime.label} is Desktop Linux glibc (needs libdl.so.2), incompatible with Android!")
                    pushLog("[Fix] Go to Settings & JRE -> tap 'Reinstall' on ${spec.runtime.label} to download the Android OpenJDK build.")
                    return@withContext
                }

                // Preload core JRE libraries with RTLD_GLOBAL so dlsym(RTLD_DEFAULT, "JVM_FindClassFromBootLoader") succeeds
                AetherNativeBridge.nativePreloadJreGlobal(runtimeDir.absolutePath)

                // Change native working directory to minecraftDir before JLI_Launch
                AetherNativeBridge.nativeChdir(paths.minecraftDir.absolutePath)
                AetherNativeBridge.nativeSetEnv("user.dir", paths.minecraftDir.absolutePath)
                pushLog("[JVM-JNI] Starting Minecraft via in-process JLI_Launch (${libJli.name})...")
                val jliArgs = (listOf(javaBin.absolutePath) + spec.jvmCommand).toTypedArray()
                playtime.startSession(instanceId)
                val exitCode = AetherNativeBridge.nativeLaunchJli(libJli.absolutePath, jliArgs)
                playtime.endSession()
                pushLog("[JVM-JNI] JLI_Launch returned exitCode=$exitCode")
                if (exitCode != 0) {
                    val crashDir = File(paths.minecraftDir, "crash-reports")
                    val latestCrash = crashDir.listFiles()?.maxByOrNull { it.lastModified() }
                    if (latestCrash != null && System.currentTimeMillis() - latestCrash.lastModified() < 30_000L) {
                        pushLog("=== MINECRAFT CRASH REPORT (${latestCrash.name}) ===")
                        latestCrash.readLines().take(45).forEach { pushLog(it) }
                    }
                }
                withContext(Dispatchers.Main) {
                    processExitCode = exitCode
                    pushLog("[JVM-JNI] JLI_Launch finished with code $exitCode")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    pushLog("[JVM Error] ${e.message}")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
            .onSizeChanged {
                screenSize = it
                if (cursorPos == Offset(640f, 360f)) {
                    cursorPos = Offset(it.width / 2f, it.height / 2f)
                }
            }
    ) {
        // 1. Native SurfaceView Layer (OpenGL ES / LTW / GL4ES / Zink Target)
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(Color.TRANSPARENT)
                    surfaceViewRef = this
                    post { applySurfaceScale(surfaceScale) }
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            if (AetherNativeBridge.isNativeLoaded) {
                                AetherNativeBridge.nativeSetSurface(holder.surface, width, height)
                            }
                            surfaceReady = true
                            pushLog("[Surface] Native SurfaceView bound (${width}x${height}) | JNI=${AetherNativeBridge.isNativeLoaded}")
                        }
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            if (AetherNativeBridge.isNativeLoaded) {
                                AetherNativeBridge.nativeSetSurface(holder.surface, width, height)
                            }
                            pushLog("[Surface] Resized to ${width}x${height}")
                        }
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            if (AetherNativeBridge.isNativeLoaded) {
                                AetherNativeBridge.nativeSetSurface(null, 0, 0)
                            }
                            surfaceReady = false
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Touch Gesture & Virtual Mouse Trackpad Layer
        if (controls.touchGesturesEnabled && !editLayoutMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(controls.mouseSensitivity, mouseActive) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x * controls.mouseSensitivity
                            val dy = dragAmount.y * controls.mouseSensitivity
                            val nextPos = Offset(
                                x = (cursorPos.x + dx).coerceIn(0f, screenSize.width.toFloat()),
                                y = (cursorPos.y + dy).coerceIn(0f, screenSize.height.toFloat())
                            )
                            cursorPos = nextPos
                            sendCursor(nextPos)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { tapOffset ->
                                if (mouseActive) {
                                    cursorPos = tapOffset
                                    sendCursor(tapOffset)
                                }
                                dispatchKeyInput("MOUSE_LEFT", true)
                                dispatchKeyInput("MOUSE_LEFT", false)
                            },
                            onDoubleTap = {
                                dispatchKeyInput("MOUSE_RIGHT", true)
                                dispatchKeyInput("MOUSE_RIGHT", false)
                            },
                            onLongPress = {
                                dispatchKeyInput("MOUSE_RIGHT", true)
                                dispatchKeyInput("MOUSE_RIGHT", false)
                            }
                        )
                    }
            )
        }

        // 3. Live JVM / Surface Output Console Overlay (Toggleable)
        if (showConsoleOverlay) {
            val listState = rememberLazyListState()
            LaunchedEffect(gameLogs.size) {
                if (gameLogs.isNotEmpty()) {
                    listState.animateScrollToItem(gameLogs.size - 1)
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.62f)
                    .fillMaxHeight(0.55f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(androidx.compose.ui.graphics.Color(0xCC0A0E17))
                    .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "MINECRAFT ${initialConfig.selectedVersion} • ${initialConfig.renderer.shortName} OUTPUT",
                        color = primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Hide Console",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.clickable { showConsoleOverlay = false }
                        )
                        Text(
                            "Exit",
                            color = androidx.compose.ui.graphics.Color(0xFFF87171),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onExitGame() }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                    items(gameLogs) { log ->
                        Text(
                            text = log,
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        }

        // 4. Virtual Control Buttons Overlay (WASD, 1-9, Actions, Custom Draggable)
        if (controlsVisible) {
            controls.buttons.forEach { btn ->
                val isToggled = toggledKeys[btn.id] == true
                val isPressed = pressedKeys[btn.keyCode] == true || isToggled
                val scaledSizeDp = (btn.sizeDp * controls.buttonScale).dp
                val posX = (btn.xFraction * screenSize.width).roundToInt()
                val posY = (btn.yFraction * screenSize.height).roundToInt()

                Box(
                    modifier = Modifier
                        .offset { IntOffset(posX, posY) }
                        .size(scaledSizeDp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isPressed) primary.copy(alpha = (controls.buttonOpacity + 0.22f).coerceAtMost(0.95f))
                            else androidx.compose.ui.graphics.Color.Black.copy(alpha = controls.buttonOpacity * 0.65f)
                        )
                        .border(
                            width = if (editLayoutMode) 1.5.dp else 1.dp,
                            color = if (editLayoutMode) secondary else if (isPressed) primary else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .then(
                            if (editLayoutMode) {
                                Modifier.pointerInput(btn.id) {
                                    detectDragGestures(
                                        onDragEnd = { persistControls(controls, buttonsChanged = true) }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        if (screenSize.width > 0 && screenSize.height > 0) {
                                            val updatedList = controls.buttons.map { item ->
                                                if (item.id == btn.id) {
                                                    item.copy(
                                                        xFraction = (item.xFraction + dragAmount.x / screenSize.width).coerceIn(0f, 0.94f),
                                                        yFraction = (item.yFraction + dragAmount.y / screenSize.height).coerceIn(0f, 0.90f)
                                                    )
                                                } else item
                                            }
                                            controls = controls.copy(buttons = updatedList)
                                        }
                                    }
                                }
                            } else {
                                Modifier.pointerInput(btn.id) {
                                    detectTapGestures(
                                        onPress = {
                                            if (btn.isToggle) {
                                                val nextState = !(toggledKeys[btn.id] ?: false)
                                                toggledKeys[btn.id] = nextState
                                                dispatchKeyInput(btn.keyCode, nextState)
                                            } else {
                                                dispatchKeyInput(btn.keyCode, true)
                                                tryAwaitRelease()
                                                dispatchKeyInput(btn.keyCode, false)
                                            }
                                        }
                                    )
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = btn.label,
                        color = if (isPressed) androidx.compose.ui.graphics.Color.Black else TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // 5. Top-Center Floating Quick Menu Pill
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(CircleShape)
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f))
                .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.15f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Mouse,
                contentDescription = "Mouse",
                tint = if (mouseActive) primary else TextSecondary,
                modifier = Modifier.size(15.dp).clickable { mouseActive = !mouseActive }
            )
            Icon(
                Icons.Rounded.SportsEsports,
                contentDescription = "Controls",
                tint = if (controlsVisible) secondary else TextSecondary,
                modifier = Modifier.size(15.dp).clickable { controlsVisible = !controlsVisible }
            )
            Icon(
                Icons.Rounded.Keyboard,
                contentDescription = "A-Z Keyboard",
                tint = if (showFullKeyboard) primary else TextSecondary,
                modifier = Modifier.size(15.dp).clickable { showFullKeyboard = !showFullKeyboard }
            )
            Icon(
                Icons.Rounded.Terminal,
                contentDescription = "Console",
                tint = if (showConsoleOverlay) primary else TextSecondary,
                modifier = Modifier.size(15.dp).clickable { showConsoleOverlay = !showConsoleOverlay }
            )
            Icon(
                Icons.Rounded.Tune,
                contentDescription = "Control Settings",
                tint = TextPrimary,
                modifier = Modifier.size(15.dp).clickable { showQuickSettings = !showQuickSettings }
            )
            Icon(
                Icons.Rounded.Logout,
                contentDescription = "Exit",
                tint = androidx.compose.ui.graphics.Color(0xFFF87171),
                modifier = Modifier.size(15.dp).clickable { onExitGame() }
            )
        }

        // 6. Full A-Z, 0-9 & Symbols Virtual Keyboard Overlay
        if (showFullKeyboard) {
            FullSymbolKeyboardOverlay(
                primary = primary,
                onKeyPress = { keyLabel, code ->
                    dispatchKeyInput(code, true)
                    dispatchKeyInput(code, false)
                },
                onClose = { showFullKeyboard = false },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // 7. In-Game Quick Control & Mouse Customizer Drawer
        if (showQuickSettings) {
            InGameControlSettingsDialog(
                controls = controls,
                editLayoutMode = editLayoutMode,
                onToggleEditLayout = { editLayoutMode = !editLayoutMode },
                onUpdateControls = { updated ->
                    controls = updated
                    mouseActive = updated.virtualMouseEnabled
                    controlsVisible = updated.virtualControlsEnabled
                    persistControls(updated, buttonsChanged = false)
                },
                onResetDefault = {
                    val reset = ControlsSettings()
                    controls = reset
                    layoutStore.clearForInstance(instanceId)
                    layoutName = null
                    prefs.saveControls(reset)
                },
                onDismiss = {
                    editLayoutMode = false
                    showQuickSettings = false
                }
            )
        }

        // 7b. Tombol melayang + menu overlay (resolusi, kontrol, RAM, keluar)
        FloatingGameMenu(
            FloatingMenuState(
                screenSize = screenSize,
                initialX = floatPos.first,
                initialY = floatPos.second,
                surfaceScale = surfaceScale,
                layoutName = layoutName,
                libraryNames = libraryNames,
                editLayoutMode = editLayoutMode,
                xmxMb = initialConfig.ramAllocationMb,
                onPositionSaved = { x, y -> prefs.saveFloatButton(x, y) },
                onSurfaceScale = { value ->
                    surfaceScale = value
                    prefs.putSetting("surface_scale", value.toString())
                    applySurfaceScale(value)
                },
                onPreset = { name -> applyLayout(ControlLayouts.preset(name)) },
                onLibrary = { name ->
                    layoutStore.listLibrary().firstOrNull { it.name == name }?.let { applyLayout(it) }
                },
                onToggleEdit = {
                    editLayoutMode = !editLayoutMode
                    libraryNames = layoutStore.listLibrary().map { it.name }
                },
                onExit = onExitGame
            )
        )

        // 8. Custom Virtual Mouse Pointer Layer (4 Selectable Pointer Styles)
        if (mouseActive) {
            val dynamicShape: CursorShape? = if (controls.dynamicCursor) {
                when {
                    GLFW.isGrabbed -> CursorShape.ARROW
                    CursorContext.textInputHint -> CursorShape.IBEAM
                    else -> CursorContext.shape
                }
            } else null
            VirtualMouseCursorOverlay(
                position = cursorPos,
                dynamicShape = dynamicShape,
                style = controls.mouseCursorStyle,
                primaryColor = primary,
                accentColor = secondary
            )
        }
    }
}

@Composable
private fun VirtualMouseCursorOverlay(
    position: Offset,
    dynamicShape: CursorShape?,
    style: MouseCursorStyle,
    primaryColor: androidx.compose.ui.graphics.Color,
    accentColor: androidx.compose.ui.graphics.Color
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val x = position.x
        val y = position.y

        if (dynamicShape == CursorShape.HAND) {
            // Tangan menunjuk: ujung jari telunjuk tepat di titik cursor.
            val white = androidx.compose.ui.graphics.Color.White
            val dark = androidx.compose.ui.graphics.Color.Black
            val parts = listOf(
                Offset(x - 3f, y) to androidx.compose.ui.geometry.Size(7f, 18f),
                Offset(x - 12f, y + 14f) to androidx.compose.ui.geometry.Size(26f, 17f),
                Offset(x - 14f, y + 18f) to androidx.compose.ui.geometry.Size(6f, 9f)
            )
            parts.forEach { (o, sz) ->
                drawRoundRect(dark, o - Offset(1.5f, 1.5f), androidx.compose.ui.geometry.Size(sz.width + 3f, sz.height + 3f), androidx.compose.ui.geometry.CornerRadius(4f))
            }
            parts.forEach { (o, sz) ->
                drawRoundRect(white, o, sz, androidx.compose.ui.geometry.CornerRadius(3f))
            }
            return@Canvas
        }
        if (dynamicShape == CursorShape.IBEAM) {
            val white = androidx.compose.ui.graphics.Color.White
            val dark = androidx.compose.ui.graphics.Color.Black
            fun ibeam(c: androidx.compose.ui.graphics.Color, w: Float) {
                drawLine(c, Offset(x, y - 15f), Offset(x, y + 15f), strokeWidth = w)
                drawLine(c, Offset(x - 6f, y - 15f), Offset(x + 6f, y - 15f), strokeWidth = w)
                drawLine(c, Offset(x - 6f, y + 15f), Offset(x + 6f, y + 15f), strokeWidth = w)
            }
            ibeam(dark, 5f)
            ibeam(white, 2.5f)
            return@Canvas
        }

        when (style) {
            MouseCursorStyle.CLASSIC_ARROW -> {
                val arrow = Path().apply {
                    moveTo(x, y)
                    lineTo(x, y + 34f)
                    lineTo(x + 9f, y + 26f)
                    lineTo(x + 16f, y + 39f)
                    lineTo(x + 21f, y + 36f)
                    lineTo(x + 14f, y + 23f)
                    lineTo(x + 25f, y + 23f)
                    close()
                }
                drawPath(arrow, color = androidx.compose.ui.graphics.Color.White)
                drawPath(arrow, color = primaryColor, style = Stroke(width = 2.5f))
            }
            MouseCursorStyle.CROSSHAIR -> {
                drawLine(primaryColor, Offset(x - 16f, y), Offset(x + 16f, y), strokeWidth = 3f)
                drawLine(primaryColor, Offset(x, y - 16f), Offset(x, y + 16f), strokeWidth = 3f)
                drawCircle(androidx.compose.ui.graphics.Color.White, radius = 3f, center = Offset(x, y))
            }
            MouseCursorStyle.NEON_DOT -> {
                drawCircle(primaryColor.copy(alpha = 0.35f), radius = 16f, center = Offset(x, y))
                drawCircle(primaryColor, radius = 12f, center = Offset(x, y), style = Stroke(width = 3f))
                drawCircle(accentColor, radius = 4f, center = Offset(x, y))
            }
            MouseCursorStyle.DIAMOND_SWORD -> {
                val diamond = Path().apply {
                    moveTo(x, y)
                    lineTo(x + 24f, y + 12f)
                    lineTo(x + 14f, y + 16f)
                    lineTo(x + 10f, y + 26f)
                    close()
                }
                drawPath(diamond, color = accentColor)
                drawPath(diamond, color = androidx.compose.ui.graphics.Color.White, style = Stroke(width = 2f))
            }
        }
    }
}

@Composable
private fun FullSymbolKeyboardOverlay(
    primary: androidx.compose.ui.graphics.Color,
    onKeyPress: (String, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "=", "~", "/"),
        listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "[", "]", "\\"),
        listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'", "ENTER"),
        listOf("Z", "X", "C", "V", "B", "N", "M", ",", ".", "?", "!", "@", "#", "_"),
        listOf("F1", "F2", "F3", "F5", "F11", "TAB", "SPACE", "BACKSPACE", "ESC")
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Color(0xE60B0F19))
            .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("FULL VIRTUAL KEYBOARD (A-Z • 0-9 • SYMBOLS • F-KEYS)", color = primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("CLOSE [X]", color = androidx.compose.ui.graphics.Color(0xFFF87171), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() })
        }

        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowKeys.forEach { k ->
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = if (k.length > 2) 56.dp else 32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f))
                            .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .clickable { onKeyPress(k, "KEY_$k") }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(k, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun InGameControlSettingsDialog(
    controls: ControlsSettings,
    editLayoutMode: Boolean,
    onToggleEditLayout: () -> Unit,
    onUpdateControls: (ControlsSettings) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("In-Game Controls & Mouse Settings", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onToggleEditLayout,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (editLayoutMode) secondary else primary,
                            contentColor = androidx.compose.ui.graphics.Color.Black
                        ),
                        modifier = Modifier.weight(1f).height(32.dp)
                    ) {
                        Text(if (editLayoutMode) "Done Dragging" else "Drag Button Positions", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onResetDefault, modifier = Modifier.height(32.dp)) {
                        Text("Reset", fontSize = 10.sp)
                    }
                }

                Text("Mouse Cursor Style:", color = TextSecondary, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    MouseCursorStyle.entries.forEach { style ->
                        val sel = controls.mouseCursorStyle == style
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) primary.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.3f))
                                .border(1.dp, if (sel) primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onUpdateControls(controls.copy(mouseCursorStyle = style)) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(style.label, color = if (sel) primary else TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text("Mouse Sensitivity: ${String.format("%.1fx", controls.mouseSensitivity)}", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = controls.mouseSensitivity,
                    onValueChange = { onUpdateControls(controls.copy(mouseSensitivity = it)) },
                    valueRange = 0.3f..3.0f,
                    modifier = Modifier.height(22.dp)
                )

                Text("Button Size Scale: ${(controls.buttonScale * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = controls.buttonScale,
                    onValueChange = { onUpdateControls(controls.copy(buttonScale = it)) },
                    valueRange = 0.6f..1.5f,
                    modifier = Modifier.height(22.dp)
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.height(32.dp)) {
                Text("Save & Close", fontSize = 11.sp)
            }
        }
    )
}
