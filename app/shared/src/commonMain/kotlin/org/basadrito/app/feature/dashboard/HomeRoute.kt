package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.domain.calendar.institutionDate
import kotlin.time.Clock

/** Compact previews and an expandable summary; course details belong to Courses. */
@Composable
fun HomeRoute(access: PortalAccess, createViewModel: () -> DashboardViewModel, onCourses: () -> Unit,
    onCalendar: () -> Unit = onCourses) {
    val model: DashboardViewModel = viewModel { createViewModel() }
    val state by model.state.collectAsStateWithLifecycle()
    val academic by model.academicState.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val carousel = rememberLazyListState()
    // Observe only the header transition, not every pixel of scroll in this scope.
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val carouselPage by remember { derivedStateOf { carousel.firstVisibleItemIndex / 2 } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = Clock.System.now() } }
    val name = access.student.fullName.trim().substringBefore(' ').lowercase().replaceFirstChar { it.uppercase() }
    val ordered = remember(state.courses, academic.snapshot.classes, now) {
        state.courses.sortedBy { nextClass(it, state.courses, academic.snapshot.classes, now)
            ?.let { row -> civilClassInstant(row.startIso)?.epochSeconds } ?: Long.MAX_VALUE }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth >= 840.dp) {
        FeatureScreen("Inicio", home = true, background = Color.Transparent) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(start = 24.dp, end = 24.dp, top = 90.dp, bottom = 24.dp)) {
            Text("Hola, $name", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text(institutionDateLabel(institutionDate(now.epochSeconds)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                Surface(Modifier.weight(1.25f), shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Dashboard académico", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        DesktopAcademicOverview(academic, state.courses, now)
                        ExpandedAcademicOverview(academic, state.courses, now, onCourses, onCalendar, showCredits = false)
                        AcademicDataStatus(state, access.mode == AccessMode.LOCAL_ONLY)
                        if (access.mode != AccessMode.LOCAL_ONLY)
                            TextButton({ model.loadCourses() }, enabled = !state.isLoading && !academic.isRefreshing) { Text("Actualizar datos") }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Cursos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                TextButton(onCourses) { Text("Ver cursos") }
                            }
                            if (ordered.isEmpty()) Text("No hay cursos disponibles.", style = MaterialTheme.typography.bodySmall)
                            else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(ordered, key = { it.id }) { course -> HomeCourseCard(course, state.courses, academic.snapshot, now, onCourses) }
                            }
                        }
                    }
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactPendingTasks(academic, state.courses, now)
                            PersonalTasks(model)
                        }
                    }
                }
            }
            }
        }
    } else {
    FeatureScreen("Hola, $name", subtitle = institutionDateLabel(institutionDate(now.epochSeconds)),
        scrolled = scrolled, home = true) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth()) {
                FeatureBackdrop(Modifier.matchParentSize(), home = true)
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().align(Alignment.TopCenter)
                    .padding(start = 18.dp, end = 14.dp, top = 95.dp, bottom = 4.dp)) {
                    Surface(Modifier.fillMaxWidth().testTag("home-summary"), shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Dashboard académico", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (state.isLoading || academic.isRefreshing) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            }
                            Text("Tu progreso académico en un solo lugar", fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            CompactAcademicOverview(academic, state.courses)
                            if (expanded) ExpandedAcademicOverview(academic, state.courses, now, onCourses, onCalendar)
                        }
                    }
                    IconButton({ expanded = !expanded }, Modifier.align(Alignment.CenterHorizontally).size(44.dp)) {
                        HomeChevron(expanded, if (expanded) "Contraer dashboard" else "Expandir dashboard")
                    }
                }
            }
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal = 14.dp)
                .padding(top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AcademicDataStatus(state, access.mode == AccessMode.LOCAL_ONLY)
                state.errorMessage?.let {
                    TextButton({ model.loadCourses() }, enabled = !state.isLoading) { Text("Reintentar") }
                }
                if (!expanded) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cursos", fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(onCourses, contentPadding = PaddingValues(2.dp), modifier = Modifier.height(32.dp)) {
                            Text("Ver todas (${state.courses.size})", fontSize = 12.sp)
                        }
                    }
                    LazyRow(state = carousel, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(ordered, key = { it.id }) { course -> HomeCourseCard(course, state.courses, academic.snapshot, now, onCourses) }
                    }
                    if (state.source != null && state.courses.isEmpty()) Text("No hay cursos disponibles en el aula virtual.", style = MaterialTheme.typography.bodySmall)
                    if (ordered.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
                        repeat((ordered.size + 1) / 2) { page ->
                            Box(Modifier.padding(4.dp).size(8.dp).background(
                                if (page == carouselPage) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outlineVariant, CircleShape))
                        }
                    }
                    CompactPendingTasks(academic, state.courses, now)
                }
                if (access.mode != AccessMode.LOCAL_ONLY)
                    TextButton({ model.loadCourses() }, enabled = !state.isLoading && !academic.isRefreshing) { Text("Actualizar datos") }
                PersonalTasks(model)
            }
        }
    }
    }
    }
}
