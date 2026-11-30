package org.basadrito.app.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.AssignmentUploadPolicy
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

internal class AssignmentDraftController(
    private val accountId: String,
    private val courseId: Int,
    private val model: DashboardViewModel,
    private val scope: CoroutineScope,
    private val selectFile: (suspend () -> AssignmentUploadFile?)?,
    private val onSaved: (AcademicTask) -> Unit,
) {
    var task by mutableStateOf<AcademicTask?>(null)
        private set

    var policy by mutableStateOf<AssignmentUploadPolicy?>(null)
        private set

    var file by mutableStateOf<AssignmentUploadFile?>(null)
        private set

    var busy by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    val canSelect
        get() = selectFile != null

    fun prepare(selected: AcademicTask) {
        if (busy) return
        task = selected
        policy = null
        file = null
        error = null
        busy = true
        scope.launch {
            try {
                policy = model.inspectAssignment(accountId, courseId, selected.id).getOrThrow()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_INSPECTION, failure)
                error = "No se pudo consultar la configuración de la tarea."
            } finally {
                busy = false
            }
        }
    }

    fun select() {
        val picker = selectFile ?: return
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                file = picker()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_SELECTION, failure)
                error = "No se pudo leer el archivo seleccionado."
            } finally {
                busy = false
            }
        }
    }

    fun save() {
        val selected = task ?: return
        val upload = file ?: return
        if (busy || policy?.canStartFileDraft != true) return
        busy = true
        error = null
        scope.launch {
            try {
                model.saveAssignmentDraft(accountId, courseId, selected.id, upload).getOrThrow()
                task = null
                file = null
                policy = null
                onSaved(selected)
                model.loadCourses()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_DRAFT, failure)
                error = "No se pudo confirmar el borrador. Revisa Moodle antes de reintentar."
            } finally {
                busy = false
            }
        }
    }

    fun dismiss() {
        if (busy) return
        task = null
        file = null
        policy = null
        error = null
    }
}
