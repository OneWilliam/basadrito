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
        if (state.submitting || state.savingDraft) return
        state = TaskDetailUiState()
        task = null
    }

    fun load() {
        val id = task?.id ?: return
        if (state.busy) return
        state = state.copy(loading = true, loadError = null)
        scope.launch {
            try {
                val detail = model.assignmentDetail(accountId, courseId, id).getOrThrow()
                if (task?.id != id) return@launch
                state =
                    state.copy(
                        detail = detail,
                        loading = false,
                        loadError = null,
                        actionError = null,
                    )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (task?.id != id) return@launch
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
        val policy = state.detail?.policy ?: return
        if (state.busy || !policy.canStartFileDraft) return
        if (state.pickedFile == null) return
        // Sin borradores en Moodle, guardar registra la entrega: se confirma antes de enviar.
        if (!policy.drafts) {
            state = state.copy(confirming = true, actionError = null, success = null)
            return
        }
        guardarArchivo(id, "Borrador guardado en Moodle.")
    }

    /** Guarda el archivo y registra la entrega (tareas de Moodle sin borradores). */
    private fun guardarDirecto() {
        val id = task?.id ?: return
        state = state.copy(confirming = false)
        guardarArchivo(id, "Entrega enviada a Moodle.")
    }

    private fun guardarArchivo(id: Int, mensaje: String) {
        val file = state.pickedFile ?: return
        state = state.copy(savingDraft = true, actionError = null, success = null)
        scope.launch {
            try {
                model.saveAssignmentDraft(accountId, courseId, id, file).getOrThrow()
                state =
                    state.copy(
                        savingDraft = false,
                        pickedFile = null,
                        success = mensaje,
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
                            "No se pudo guardar el archivo: " +
                                (failure.message ?: "revisa Moodle antes de reintentar."),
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
                val mensaje =
                    if (state.detail?.policy?.drafts == true)
                        "Archivo reemplazado; la entrega sigue en borrador en Moodle."
                    else "Archivo reemplazado; la entrega se actualizó en Moodle."
                state =
                    state.copy(
                        savingDraft = false,
                        pickedFile = null,
                        success = mensaje,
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
                            "No se pudo reemplazar el archivo: " +
                                (failure.message ?: "revisa Moodle antes de reintentar."),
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
        val detail = state.detail ?: return
        if (!state.confirming || state.busy) return
        // Sin borradores, la confirmación es la del guardado: adjuntar ya envía.
        if (!detail.policy.drafts) {
            guardarDirecto()
            return
        }
        if (!detail.canSubmit) return
        state =
            state.copy(confirming = false, submitting = true, actionError = null, success = null)
        scope.launch {
            try {
                model.submitAssignment(accountId, courseId, id).getOrThrow()
                state =
                    state.copy(
                        submitting = false,
                        detail =
                            detail.copy(
                                canSubmit = false,
                                canReplaceFile = false,
                                state = org.basadrito.app.domain.academic.SubmissionState.SUBMITTED,
                            ),
                        success = "Entrega enviada para calificación.",
                    )
                reload(id)
                model.loadCourses()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                model.report(DiagnosticOperation.ASSIGNMENT_SUBMIT, failure)
                state =
                    state.copy(
                        submitting = false,
                        detail = null,
                        actionError =
                            "No se pudo confirmar el envío: " +
                                (failure.message ?: "revisa Moodle antes de reintentar."),
                    )
            }
        }
    }

    /** Refresca el estado real sin borrar el mensaje de la última acción. */
    private fun reload(id: Int) {
        state = state.copy(loading = true)
        scope.launch {
            try {
                val detail = model.assignmentDetail(accountId, courseId, id).getOrThrow()
                if (task?.id != id) return@launch
                state = state.copy(detail = detail, loading = false, loadError = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (task?.id != id) return@launch
                model.report(DiagnosticOperation.ASSIGNMENT_DETAIL, failure)
                state =
                    state.copy(
                        loading = false,
                        loadError = "Actualiza para comprobar el estado de la entrega.",
                    )
            }
        }
    }
}
