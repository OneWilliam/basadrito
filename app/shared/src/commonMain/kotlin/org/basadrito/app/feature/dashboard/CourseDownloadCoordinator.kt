package org.basadrito.app.feature.dashboard

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.basadrito.app.domain.academic.CourseFileSaver
import org.basadrito.app.domain.academic.DownloadSource
import org.basadrito.app.domain.academic.DownloadedCourseFile
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

/** Coordinates the file and its database record; platform storage owns actual I/O. */
internal class CourseDownloadCoordinator(
    private val model: DashboardViewModel,
    private val save: CourseFileSaver,
    private val discard: (suspend (String, Int, DownloadedCourseFile) -> Unit)?,
) {
    suspend fun download(
        account: String,
        course: Int,
        name: String,
        mime: String,
        request: DownloadSource,
        storageName: String = name,
    ): DownloadedCourseFile {
        val file = save(account, course, storageName, mime, request).copy(name = name.take(200))
        try {
            model.recordDownloadedFile(account, course, file).getOrThrow()
        } catch (error: Exception) {
            withContext(NonCancellable) {
                try {
                    discard?.invoke(account, course, file)
                } catch (cleanup: Exception) {
                    model.report(DiagnosticOperation.FILE_CLEANUP, cleanup)
                }
            }
            throw error
        }
        return file
    }
}
