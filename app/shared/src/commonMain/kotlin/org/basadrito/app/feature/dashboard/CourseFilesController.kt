package org.basadrito.app.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.domain.academic.CourseFileSaver
import org.basadrito.app.domain.academic.DownloadLimitExceededException
import org.basadrito.app.domain.academic.DownloadSource
import org.basadrito.app.domain.academic.DownloadedCourseFile
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

internal class CourseFilesController(
    private val accountId: String,
    private val courseId: Int,
    private val model: DashboardViewModel,
    private val scope: CoroutineScope,
    private val save: CourseFileSaver?,
    private val open: (suspend (String, Int, DownloadedCourseFile) -> Unit)?,
    private val discard: (suspend (String, Int, DownloadedCourseFile) -> Unit)?,
    private val publish: (String, List<HomeNotice>) -> Unit,
) {
    var savedFiles by mutableStateOf(emptyList<DownloadedCourseFile>())
        private set

    /** Nombre del archivo en curso; null cuando no hay ninguna descarga activa. */
    var downloadingName by mutableStateOf<String?>(null)
        private set

    val downloading
        get() = downloadingName != null

    val canDownload
        get() = save != null && !downloading

    suspend fun refresh() {
        model
            .downloadedFiles(courseId)
            .onSuccess { savedFiles = it }
            .onFailure { error ->
                model.report(DiagnosticOperation.FILE_LIST, error)
                publish(
                    "files:$courseId",
                    listOf(
                        HomeNotice(
                            "files:$courseId",
                            "No se pudieron consultar los archivos guardados",
                            "Inténtalo de nuevo.",
                            false,
                        )
                    ),
                )
            }
    }

    fun openFile(file: DownloadedCourseFile) {
        val opener = open ?: return
        scope.launch {
            try {
                opener(accountId, courseId, file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                model.report(DiagnosticOperation.FILE_OPEN, error)
                publish(
                    "files:$courseId",
                    listOf(
                        HomeNotice(
                            "files:$courseId",
                            "No se pudo abrir el archivo guardado",
                            "Comprueba que el archivo y una aplicación compatible estén disponibles.",
                            false,
                        )
                    ),
                )
            }
        }
    }

    fun download(name: String, mime: String, storageName: String = name, request: DownloadSource) {
        val saver = save ?: return
        if (downloading) return
        downloadingName = name
        scope.launch {
            try {
                val file =
                    CourseDownloadCoordinator(model, saver, discard)
                        .download(accountId, courseId, name, mime, request, storageName)
                refresh()
                publish("download:$courseId", emptyList())
                openFile(file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                model.report(DiagnosticOperation.FILE_DOWNLOAD, error)
                val detail =
                    if (error is DownloadLimitExceededException)
                        "El archivo supera el límite de descarga de 50 MB."
                    else "Revisa la conexión y vuelve a intentarlo."
                publish(
                    "download:$courseId",
                    listOf(
                        HomeNotice(
                            "download:$courseId",
                            "No se pudo descargar el archivo",
                            detail,
                            false,
                        )
                    ),
                )
            } finally {
                downloadingName = null
            }
        }
    }
}
