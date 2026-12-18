package org.basadrito.app.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.basadrito.app.feature.dashboard.findSaved
import org.basadrito.app.feature.dashboard.storageName
import org.basadrito.app.designsystem.DesktopPill
import org.basadrito.app.designsystem.LocalGlassPalette
import org.basadrito.app.designsystem.LocalNotificationCenter
import org.basadrito.app.domain.academic.CourseFile
import org.basadrito.app.domain.academic.CourseFileSaver
import org.basadrito.app.domain.academic.DownloadedCourseFile
import org.basadrito.app.feature.dashboard.CourseFilesController
import org.basadrito.app.feature.dashboard.DashboardViewModel
import org.basadrito.app.navigation.AppDestination

@Composable
internal fun ConsultantAcademicCards(
    cards: List<ConsultantAcademicCard>,
    onNavigate: (AppDestination) -> Unit,
    onOpenFile: ((Int, CourseFile) -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val uriHandler = LocalUriHandler.current
    for (card in cards) {
        var linkFailed by remember(card.documentUrl) { mutableStateOf(false) }
        Column(
            Modifier.fillMaxWidth().background(palette.panel, RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, palette.panelBorder), RoundedCornerShape(12.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(card.title, color = palette.strong, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(card.source, color = palette.muted, fontSize = 10.sp)
            card.rows.forEach { Text(it, color = palette.strong, fontSize = 11.sp) }
            card.attachment?.let { attachment ->
                if (onOpenFile != null) {
                    DesktopPill("Abrir archivo", height = 40.dp, onClick = { onOpenFile(attachment.courseId, attachment.file) })
                }
            }
            card.destination?.let { destination ->
                DesktopPill(card.destinationLabel, height = 40.dp, onClick = { onNavigate(destination) })
            }
            card.documentUrl?.let { url ->
                DesktopPill("Abrir PDF oficial", height = 40.dp, onClick = {
                    linkFailed = runCatching { uriHandler.openUri(url) }.isFailure
                })
                if (linkFailed) Text("No se pudo abrir el documento en el navegador.", color = palette.muted, fontSize = 11.sp)
            }
        }
    }
}

/** Opens an authenticated course file only after the student taps its action. */
@Composable
internal fun rememberConsultantFileOpener(
    account: String,
    model: DashboardViewModel,
    save: CourseFileSaver?,
    open: (suspend (String, Int, DownloadedCourseFile) -> Unit)?,
    discard: (suspend (String, Int, DownloadedCourseFile) -> Unit)?,
): ((Int, CourseFile) -> Unit)? {
    val scope = rememberCoroutineScope()
    val notifications = LocalNotificationCenter.current
    val controllers = remember(account, model, save, open, discard, notifications) {
        mutableMapOf<Int, CourseFilesController>()
    }
    if (save == null || open == null) return null
    return { courseId, file ->
        val controller = controllers.getOrPut(courseId) {
            CourseFilesController(
                account, courseId, model, scope, save, open, discard,
            ) { group, notices -> notifications?.publish(group, notices) }
        }
        val mime = file.mimeType.ifBlank {
            if (file.name.endsWith(".pdf", ignoreCase = true)) "application/pdf"
            else "application/octet-stream"
        }
        scope.launch {
            controller.refresh()
            val existing = file.findSaved(controller.savedFiles, unique = false)
            if (existing != null) controller.openFile(existing)
            else controller.download(file.name, mime, file.storageName()) { write ->
                model.streamCourseFile(courseId, file, write)
            }
        }
    }
}
