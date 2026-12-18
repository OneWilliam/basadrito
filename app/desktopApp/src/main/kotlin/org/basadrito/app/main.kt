package org.basadrito.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jetbrains.JBR
import com.jetbrains.WindowDecorations
import java.awt.AWTEvent
import java.awt.Color
import java.awt.Dimension
import java.awt.Frame
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.SwingUtilities
import org.basadrito.app.designsystem.LocalDesktopAvatarVisible
import org.basadrito.app.designsystem.LocalDesktopPreferences
import org.basadrito.app.designsystem.LocalWindowCaptionHeight
import org.basadrito.app.designsystem.LocalWindowControlsInset
import org.basadrito.app.designsystem.LocalWindowHitTestState
import org.basadrito.app.designsystem.WindowControls
import org.basadrito.app.designsystem.WindowHitTestState
import org.basadrito.app.feature.settings.LocalAppUpdateControls

fun main() = application {
    val dependencies = remember { DesktopAppDependencies() }
    val updates = desktopUpdateControls { exitApplication() }
    val notifications = remember { DesktopSystemNotifications() }
    val desktopPreferences = remember { WindowsDesktopPreferences() }
    val stayInTray by desktopPreferences.stayInTray.collectAsState()
    val piperVoice = remember { DesktopPiperVoice() }
    val whisperStt = remember { DesktopWhisperStt() }
    val consultantModes = remember { DesktopConsultantModes() }
    val notificationPreferences = remember { WindowsNotificationPreferences() }
    var windowVisible by remember { mutableStateOf(true) }
    var activationRequest by remember { mutableStateOf(0) }
    val showWindow: () -> Unit = {
        windowVisible = true
        activationRequest++
    }
    val activationFile = remember {
        System.getenv("BASADRITO_ACTIVATION_FILE")?.let { Path.of(it) }
    }
    LaunchedEffect(activationFile) {
        if (activationFile != null) watchDesktopActivation(activationFile, showWindow)
    }
    val windowState = rememberWindowState(width = 1360.dp, height = 900.dp)
    var darkAppearance by remember { mutableStateOf(false) }
    val palette by dependencies.container.appearance.colorPalette.collectAsState()
    SideEffect {
        notifications.menu.dark = darkAppearance
        notifications.menu.accent =
            Color((if (darkAppearance) palette.dark else palette.light).toArgb())
    }
    val iconChoice by desktopPreferences.icon.collectAsState()
    val useRed = iconChoice.red(darkAppearance)
    LaunchedEffect(useRed, activationFile) {
        if (activationFile != null && System.getenv("BASADRITO_UPDATE_DIRECTORY") != null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    java.nio.file.Files.writeString(
                        activationFile.resolveSibling("icon"),
                        if (useRed) "red" else "black",
                    )
                }
            }
        }
    }
    val icon =
        remember(useRed) {
            AppIcon.image(256, useRed)?.let { BitmapPainter(it.toComposeImageBitmap()) }
                ?: BitmapPainter(
                    loadImageBitmap(
                        requireNotNull(object {}.javaClass.getResourceAsStream("/basadrito.png"))
                    )
                )
        }
    val trayAvailable = remember {
        notifications.start(showWindow, { exitApplication() })
    }
    val closeWindow: () -> Unit =
        remember(trayAvailable, stayInTray) {
            { if (trayAvailable && stayInTray) windowVisible = false else exitApplication() }
        }
    val decorations = remember {
        JBR.getWindowDecorations().also {
            check(it != null || !System.getProperty("os.name").startsWith("Windows")) {
                "Los controles de ventana sin barra de título requieren JetBrains Runtime. Ejecuta :app:desktopApp:run con Gradle."
            }
        }
    }
    val titleBar = remember(decorations) { decorations?.let(::createDesktopTitleBar) }
    val hitTestState = remember { WindowHitTestState() }
    var windowControlsInset by remember { mutableStateOf(0.dp) }
    var windowCaptionHeight by remember { mutableStateOf(0.dp) }
    var maximized by remember { mutableStateOf(false) }
    DisposableEffect(dependencies) {
        onDispose {
            piperVoice.detener()
            whisperStt.cancelar()
            notifications.close()
            dependencies.close()
        }
    }
    val searchShortcut = remember {
        kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    }
    Window(
        onPreviewKeyEvent = { event ->
            event.isCtrlPressed &&
                event.key == Key.K &&
                event.type == KeyEventType.KeyDown &&
                searchShortcut.tryEmit(Unit)
        },
        onCloseRequest = closeWindow,
        visible = windowVisible,
        title = if (desktopBeta) "Basadrito Beta" else "Basadrito",
        state = windowState,
        icon = icon,
        undecorated = false,
    ) {
        LaunchedEffect(window, activationRequest) {
            if (activationRequest > 0) {
                window.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
        }
        // JBR lee las propiedades del título al adjuntarlo: cada cambio de tema
        // debe volver a adjuntar para que los botones nativos se pinten claros u oscuros.
        DisposableEffect(window, useRed) {
            window.iconImages = AppIcon.windowImages(useRed)
            notifications.updateIcon(useRed)
            onDispose {}
        }
        DisposableEffect(darkAppearance, window, decorations, titleBar) {
            window.minimumSize = Dimension(720, 520)
            if (decorations != null && titleBar != null) {
                titleBar.putProperty("controls.dark", darkAppearance)
                decorations.setCustomTitleBar(window, titleBar)
                windowControlsInset = titleBar.rightInset.dp
                windowCaptionHeight = titleBar.height.dp
            }
            onDispose { if (decorations != null) decorations.setCustomTitleBar(window, null) }
        }
        SideEffect { window.background = if (darkAppearance) Color(0x0C0C0C) else Color(0xF4F1F1) }
        DisposableEffect(window) {
            val listener =
                object : ComponentAdapter() {
                    override fun componentResized(event: ComponentEvent) {
                        maximized = window.extendedState and Frame.MAXIMIZED_BOTH != 0
                    }
                }
            window.addComponentListener(listener)
            onDispose { window.removeComponentListener(listener) }
        }
        val windowControls =
            remember(window, closeWindow) {
                WindowControls(
                    minimize = { window.isMinimized = true },
                    toggleMaximize = {
                        val nowMaximized = window.extendedState and Frame.MAXIMIZED_BOTH != 0
                        window.extendedState =
                            if (nowMaximized) Frame.NORMAL else Frame.MAXIMIZED_BOTH
                    },
                    close = closeWindow,
                    isMaximized = { maximized },
                )
            }
        // Compose dibuja también sobre la franja de botones nativos. JBR conserva el arrastre
        // en el resto de la barra y cede el hit-test a Compose solo sobre los controles propios.
        DisposableEffect(window, titleBar, hitTestState) {
            val bar = titleBar ?: return@DisposableEffect onDispose {}
            val toolkit = Toolkit.getDefaultToolkit()
            val listener = AWTEventListener { event ->
                if (
                    event is MouseEvent &&
                        event.id != MouseEvent.MOUSE_EXITED &&
                        event.id != MouseEvent.MOUSE_WHEEL
                ) {
                    val source = event.component
                    if (source != null && SwingUtilities.isDescendingFrom(source, window)) {
                        val point = SwingUtilities.convertPoint(source, event.point, window)
                        val inCaption = point.y <= bar.height
                        val controlsStart = window.width - bar.rightInset
                        val overHeaderControls =
                            inCaption &&
                                point.x < controlsStart &&
                                hitTestState.isInteractive(point.x.toFloat())
                        // JBR evalúa el hit-test por evento: hay que refrescarlo en cada uno.
                        // Fuera de la franja el contenido recibe todo; dentro solo los botones
                        // propios.
                        bar.forceHitTest(!inCaption || overHeaderControls)
                    }
                }
            }
            toolkit.addAWTEventListener(
                listener,
                AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK,
            )
            onDispose {
                toolkit.removeAWTEventListener(listener)
                bar.forceHitTest(false)
            }
        }
        val request by dependencies.mcp.request.collectAsState()
        val issued by dependencies.mcp.issued.collectAsState()
        if (issued != null || request != null) {
            org.basadrito.app.designsystem.BasadritoTheme(
                mode =
                    if (darkAppearance) org.basadrito.app.designsystem.ThemeMode.DARK
                    else org.basadrito.app.designsystem.ThemeMode.LIGHT,
                appearance = dependencies.container.appearance,
            ) {
                val key = issued
                if (key != null) {
                    org.basadrito.app.feature.settings.McpKeyDialog(
                        key.name,
                        dependencies.mcp.state.value.url,
                        { dependencies.mcp.copySecret(key) },
                        { dependencies.mcp.issued.compareAndSet(key, null) },
                    )
                } else
                    request?.let { pending ->
                        LaunchedEffect(pending) { showWindow() }
                        var failed by remember(pending) { mutableStateOf(false) }
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { pending.answer(false) },
                            title = {
                                androidx.compose.material3.Text("¿Autorizar a ${pending.name}?")
                            },
                            text = {
                                androidx.compose.material3.Text(
                                    if (failed)
                                        "No se pudo crear la clave. Revisa los permisos guardados en Ajustes."
                                    else
                                        "Este cliente local podrá consultar todas las herramientas de lectura, incluidos los archivos de Moodle. Podría enviar datos a su proveedor de IA. El nombre lo declara el cliente. Autorízalo solo si iniciaste la conexión. Para volver a conectarte sin avisos, guarda la clave en el cliente."
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.Button({
                                    failed = !dependencies.mcp.rememberClient(pending)
                                }) {
                                    androidx.compose.material3.Text("Permitir siempre")
                                }
                            },
                            dismissButton = {
                                androidx.compose.foundation.layout.FlowRow {
                                    androidx.compose.material3.TextButton({
                                        pending.answer(false)
                                    }) {
                                        androidx.compose.material3.Text("Rechazar")
                                    }
                                    androidx.compose.material3.TextButton({
                                        pending.answer(true)
                                    }) {
                                        androidx.compose.material3.Text("Solo esta sesión")
                                    }
                                }
                            },
                        )
                    }
            }
        }
        CompositionLocalProvider(
            org.basadrito.app.feature.settings.LocalMcp provides dependencies.mcp,
            org.basadrito.app.navigation.LocalSearchShortcut provides searchShortcut,
            LocalAppUpdateControls provides updates,
            LocalDesktopPreferences provides desktopPreferences,
            LocalDesktopAvatarVisible provides (windowVisible && !windowState.isMinimized),
            LocalWindowControlsInset provides windowControlsInset,
            LocalWindowCaptionHeight provides windowCaptionHeight,
            LocalWindowHitTestState provides hitTestState,
            org.basadrito.app.designsystem.LocalWindowControls provides windowControls,
            org.basadrito.app.feature.tools.LocalConsultantVoice provides piperVoice,
            org.basadrito.app.feature.tools.LocalConsultantStt provides whisperStt,
            org.basadrito.app.feature.tools.LocalConsultantModePlatform provides consultantModes,
            org.basadrito.app.feature.settings.LocalNotificationPreferences provides notificationPreferences,
        ) {
            App(
                dependencies.container,
                onDarkChanged = { darkAppearance = it },
                saveCourseFile = dependencies.courseFiles::save,
                openCourseFile = dependencies.courseFiles::open,
                discardCourseFile = dependencies.courseFiles::discard,
                selectAssignmentFile = dependencies.courseFiles::selectAssignment,
                systemNotifications = notifications,
            )
        }
    }
}

internal fun createDesktopTitleBar(
    decorations: WindowDecorations
): WindowDecorations.CustomTitleBar =
    decorations.createCustomTitleBar().apply {
        height = 88f
        // Los controles se dibujan en Compose dentro de la cabecera (mockup del usuario).
        putProperty("controls.visible", false)
        putProperty("controls.background.normal", Color(0, 0, 0, 0))
        putProperty("controls.background.inactive", Color(0, 0, 0, 0))
    }
