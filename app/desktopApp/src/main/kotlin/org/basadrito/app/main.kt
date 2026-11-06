package org.basadrito.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jetbrains.JBR
import com.jetbrains.WindowDecorations
import java.awt.Color
import java.awt.Dimension
import org.basadrito.app.designsystem.LocalWindowControlsInset

fun main() = application {
    val dependencies = remember { DesktopAppDependencies() }
    val notifications = remember { DesktopSystemNotifications() }
    var windowVisible by remember { mutableStateOf(true) }
    val windowState = rememberWindowState(width = 1200.dp, height = 675.dp)
    val icon = remember { BitmapPainter(loadImageBitmap(requireNotNull(object {}.javaClass.getResourceAsStream("/basadrito.png")))) }
    val trayAvailable = remember { notifications.start({ windowVisible = true }, { exitApplication() }) }
    val decorations = remember {
        JBR.getWindowDecorations().also {
            check(it != null || !System.getProperty("os.name").startsWith("Windows")) {
                "Los controles de ventana sin barra de título requieren JetBrains Runtime. Ejecuta :app:desktopApp:run con Gradle."
            }
        }
    }
    val titleBar = remember(decorations) { decorations?.let(::createDesktopTitleBar) }
    var darkAppearance by remember { mutableStateOf(false) }
    var windowControlsInset by remember { mutableStateOf(0.dp) }
    SideEffect { titleBar?.putProperty("controls.dark", darkAppearance) }
    DisposableEffect(dependencies) { onDispose { notifications.close(); dependencies.close() } }
    Window(
        onCloseRequest = { if (trayAvailable) windowVisible = false else exitApplication() },
        visible = windowVisible,
        title = "Basadrito",
        state = windowState,
        icon = icon,
        undecorated = false,
    ) {
        DisposableEffect(window, decorations, titleBar) {
            window.minimumSize = Dimension(720, 520)
            if (decorations != null && titleBar != null) {
                decorations.setCustomTitleBar(window, titleBar)
                windowControlsInset = titleBar.rightInset.dp
            }
            onDispose { if (decorations != null) decorations.setCustomTitleBar(window, null) }
        }
        CompositionLocalProvider(LocalWindowControlsInset provides windowControlsInset) {
            App(dependencies.container, onDarkChanged = { darkAppearance = it },
                saveCourseFile = dependencies.courseFiles::save,
                openCourseFile = dependencies.courseFiles::open,
                discardCourseFile = dependencies.courseFiles::discard,
                selectAssignmentFile = dependencies.courseFiles::selectAssignment,
                systemNotifications = notifications)
        }
    }
}

internal fun createDesktopTitleBar(decorations: WindowDecorations): WindowDecorations.CustomTitleBar =
    decorations.createCustomTitleBar().apply {
        height = 40f
        putProperty("controls.visible", true)
        putProperty("controls.background.normal", Color(0, 0, 0, 0))
        putProperty("controls.background.inactive", Color(0, 0, 0, 0))
    }
