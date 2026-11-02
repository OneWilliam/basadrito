package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.domain.courses.CourseSource
import org.basadrito.app.domain.courses.CourseCacheWarning
import kotlin.time.Instant
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.institutionToday
import kotlin.time.Clock

@Composable
fun DashboardScreen(courses: List<CourseSummary>, isLoading: Boolean, errorMessage: String?,
    onRetry: () -> Unit, sessionRemembered: Boolean = true, onBack: () -> Unit = {},
    snapshotState: DashboardUiState = DashboardUiState(), localOnly: Boolean = false, academic: AcademicFeed = AcademicFeed()) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todos") }
    val today = institutionToday()
    val todayIds = remember(courses, academic.snapshot.classes, today) {
        courses.filter { course -> academic.snapshot.classes?.any { it.startIso.take(10) == today && matchesCourse(course, it.course) } == true }.map { it.id }.toSet()
    }
    val pendingIds = remember(academic.snapshot.tasks) { academic.snapshot.tasks.orEmpty().filter { it.pending == true }.map { it.courseId }.toSet() }
    val filtered = remember(courses, query, academic.snapshot.teachers, filter, todayIds, pendingIds) { courses.filter {
        it.name.contains(query, ignoreCase = true) || it.shortName.contains(query, ignoreCase = true) ||
            academic.snapshot.teachers?.get(it.id)?.contains(query, ignoreCase = true) == true
    }.filter { when (filter) { "Hoy" -> it.id in todayIds; "Con pendientes" -> it.id in pendingIds; else -> true } } }
    val scroll = rememberLazyListState()
    val scrolled by remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 || scroll.firstVisibleItemScrollOffset > 0 } }
    FeatureScreen("Cursos", onBack, scrolled = scrolled) {
      LazyColumn(Modifier.fillMaxSize().background(if (LocalDarkAppearance.current) MaterialTheme.colorScheme.background else Color(0xFFF3F3F5)), state = scroll, contentPadding = PaddingValues(top = 76.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "course-header") {
          Box(Modifier.fillMaxWidth().height(112.dp)) {
            FeatureBackdrop(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true).height(200.dp))
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)) {
              Text(if (isLoading && snapshotState.source == null) "Consultando cursos…" else courseHeaderLabel(courses), color = if (LocalDarkAppearance.current) Color.White else BasadritoColors.ink,
                  style = MaterialTheme.typography.labelMedium)
              Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                  BasicTextField(query, { query = it }, singleLine = true,
                      textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp),
                      modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp),
                      decorationBox = { field -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                          Text("⌕", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                          Box(Modifier.weight(1f)) {
                              if (query.isEmpty()) Text("Buscar curso o docente", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                              field()
                          }
                      } })
              }
            }
          }
        }
        item(key = "course-status") {
          Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Todos", "Hoy", "Con pendientes").forEach { option ->
                    val available = when (option) { "Hoy" -> academic.snapshot.classes != null; "Con pendientes" -> academic.snapshot.tasks != null; else -> true }
                    val count = when (option) { "Hoy" -> todayIds.size; "Con pendientes" -> pendingIds.size; else -> courses.size }
                    FilterChip(selected = filter == option, onClick = { filter = option }, enabled = available,
                        shape = RoundedCornerShape(20.dp), border = null,
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.surface, containerColor = MaterialTheme.colorScheme.surface),
                        label = { Text("$option ${if (available) count else "—"}", fontSize = 11.sp) })
                }
            }
            if (!sessionRemembered) Text("No se pudo recordar el acceso. Al volver a abrir la app tendrás que iniciar sesión.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
            AcademicDataStatus(snapshotState, localOnly)
            AcademicWarnings(academic)
            if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (errorMessage != null) {
                Text(errorMessage, color = MaterialTheme.colorScheme.error)
                TextButton(onRetry, enabled = !isLoading) { Text("Reintentar") }
            }
            if (!isLoading && errorMessage == null && filtered.isEmpty()) Text(
                if (query.isBlank()) "No hay cursos disponibles en el aula virtual." else "No se encontraron cursos.",
                color = MaterialTheme.colorScheme.onBackground)
        }
        }
        itemsIndexed(filtered, key = { _, course -> course.id }) { index, course ->
            Box(Modifier.padding(horizontal = 16.dp)) { CourseCard(course, index, academic.snapshot, courses) }
        }
      }
    }
}

@Composable
internal fun AcademicDataStatus(state: DashboardUiState, localOnly: Boolean) {
    if (!localOnly && !state.refreshFailed && state.cacheWarning == null) return
    val status = when {
        localOnly -> "Sin conexión · lectura local de esta cuenta"
        state.refreshFailed -> "No se pudo actualizar · mostrando cursos guardados"
        state.source == CourseSource.CACHE -> "Cursos guardados en este dispositivo"
        else -> "Cursos actualizados desde Moodle"
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (state.source != null || localOnly)
            Text(status, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodySmall)
        state.cacheWarning?.let { warning ->
            Text(when (warning) {
                CourseCacheWarning.READ_FAILED -> "No se pudo leer la copia anterior de los cursos."
                CourseCacheWarning.WRITE_FAILED -> "Los cursos se pueden consultar, pero no quedaron guardados para usarlos sin conexión."
            }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
