package org.basadrito.app.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.AssignmentSubmissionDetail
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

/** Estado de la pantalla de tarea; separa la carga del enunciado del envío para calificación. */
internal data class TaskDetailUiState(
    val detail: AssignmentSubmissionDetail? = null,
    val loading: Boolean = false,
    val loadError: String? = null,
    val picking: Boolean = false,
    val savingDraft: Boolean = false,
    val submitting: Boolean = false,
    val confirming: Boolean = false,
    val pickedFile: AssignmentUploadFile? = null,
    val actionError: String? = null,
    val success: String? = null,
) {
    val busy: Boolean
        get() = loading || picking || savingDraft || submitting
}

/**
 * Consulta el estado real de la entrega, guarda un borrador y confirma el envío. Nunca supone un
 * resultado: tras cada acción vuelve a leer el estado de Moodle.
 */
internal class TaskDetailController(
    private val accountId: String,
    private val courseId: Int,
    private val model: DashboardViewModel,
    private val scope: CoroutineScope,
    private val selectFile: (suspend () -> AssignmentUploadFile?)?,
) {
    var task by mutableStateOf<AcademicTask?>(null)
        private set

    var state by mutableStateOf(TaskDetailUiState())
        private set

    val canSelect
        get() = selectFile != null

    fun open(selected: AcademicTask) {
        task = selected
        state = TaskDetailUiState()
        load()
    }

    /** Vuelve a la lista sin perder el estado del curso (pestaña, scroll y datos ya cargados). */
    fun close() {
        if (state.submitting) return
        state = TaskDetailUiState()
        task = null
    }

    fun load() {
        val id = task?.id ?: return
        if (state.loading) return
        state = state.copy(loading = true, loadError = null)
        scope.launch {
            try {
                val detail = model.assignmentDetail(accountId, courseId, id).getOrThrow()
                state = state.copy(detail = detail, loading = false, loadError = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_DETAIL, failure)
                state =
                    state.copy(
                        loading = false,
                        loadError =
                            "No se pudo consultar la entrega. Revisa tu conexión y vuelve a intentarlo.",
                    )
            }
        }
    }

    fun pick() {
        val picker = selectFile ?: return
        if (state.busy) return
        state = state.copy(picking = true, actionError = null, success = null)
        scope.launch {
            try {
                val file = picker()
                state = state.copy(pickedFile = file ?: state.pickedFile, picking = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_SELECTION, failure)
                state =
                    state.copy(
                        picking = false,
                        actionError = "No se pudo leer el archivo seleccionado.",
                    )
            }
        }
    }

    fun saveDraft() {
        val id = task?.id ?: return
        val file = state.pickedFile ?: return
        if (state.busy || state.detail?.policy?.canStartFileDraft != true) return
        state = state.copy(savingDraft = true, actionError = null, success = null)
        scope.launch {
            try {
                model.saveAssignmentDraft(accountId, courseId, id, file).getOrThrow()
                state =
                    state.copy(
                        savingDraft = false,
                        pickedFile = null,
                        success = "Borrador guardado en Moodle.",
                    )
                reload(id)
                model.loadCourses()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_DRAFT, failure)
                state =
                    state.copy(
                        savingDraft = false,
                        actionError =
                            "No se pudo guardar el borrador. Revisa Moodle antes de reintentar.",
                    )
            }
        }
    }

    /**
     * Reemplaza los archivos guardados de un borrador o de una entrega reabierta. Solo se ofrece
     * cuando Moodle informa que la entrega aún se puede editar.
     */
    fun replaceDraft() {
        val id = task?.id ?: return
        val file = state.pickedFile ?: return
        if (state.busy || state.detail?.canReplaceFile != true) return
        state = state.copy(savingDraft = true, actionError = null, success = null)
        scope.launch {
            try {
                model.replaceAssignmentDraft(accountId, courseId, id, file).getOrThrow()
                state =
                    state.copy(
                        savingDraft = false,
                        pickedFile = null,
                        success = "Archivo reemplazado; la entrega sigue en borrador en Moodle.",
                    )
                reload(id)
                model.loadCourses()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_DRAFT, failure)
                state =
                    state.copy(
                        savingDraft = false,
                        actionError =
                            "No se pudo reemplazar el archivo. Revisa Moodle antes de reintentar.",
                    )
            }
        }
    }

    fun requestSubmit() {
        if (state.busy || state.detail?.canSubmit != true) return
        state = state.copy(confirming = true, actionError = null, success = null)
    }

    fun dismissConfirm() {
        if (state.submitting) return
        state = state.copy(confirming = false)
    }

    fun confirmSubmit() {
        val id = task?.id ?: return
        if (state.submitting || state.detail?.canSubmit != true) return
        state =
            state.copy(confirming = false, submitting = true, actionError = null, success = null)
        scope.launch {
            try {
                model.submitAssignment(accountId, courseId, id).getOrThrow()
                state =
                    state.copy(submitting = false, success = "Entrega enviada para calificación.")
                reload(id)
                model.loadCourses()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_SUBMIT, failure)
                state =
                    state.copy(
                        submitting = false,
                        actionError =
                            "No se pudo confirmar el envío. Revisa Moodle antes de reintentar.",
                    )
            }
        }
    }

    /** Refresca el estado real sin borrar el mensaje de la última acción. */
    private fun reload(id: Int) {
        scope.launch {
            try {
                val detail = model.assignmentDetail(accountId, courseId, id).getOrThrow()
                state = state.copy(detail = detail, loadError = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_DETAIL, failure)
            }
        }
    }
}
