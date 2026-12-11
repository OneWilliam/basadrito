package org.basadrito.app.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Instant
import org.basadrito.app.designsystem.*
import org.basadrito.app.designsystem.decimalText
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.dashboard.WeightedAverage
import org.basadrito.app.feature.dashboard.globalAttendance
import org.basadrito.app.feature.dashboard.unitPerformance
import org.basadrito.app.feature.dashboard.weightedAverage

/**
 * "Más herramientas": extras y accesos laterales. Los extras sin servicio real (mapa, comunidades,
 * avance curricular) se ocultan desde [ToolAvailability] en vez de mostrarse deshabilitados.
 */
@Composable
internal fun ToolsScreen(
    courses: List<CourseSummary>,
    academic: AcademicFeed,
    grades: Result<List<CourseGradeDetail>>?,
    now: Instant,
    onAverages: () -> Unit,
    onMap: () -> Unit,
    onConsultant: () -> Unit,
    onCourses: () -> Unit,
    onCalendar: () -> Unit,
    onCourse: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val gradeList = grades?.getOrNull().orEmpty()
    val average = remember(gradeList) { weightedAverage(gradeList) }
    val performance = remember(gradeList) { unitPerformance(gradeList, 5) }
    val globalAttendance =
        remember(academic.snapshot.attendance) { globalAttendance(academic.snapshot.attendance) }
    val todayClasses =
        remember(academic.snapshot.classes, now) { classesToday(academic.snapshot.classes, now) }
    val recents = remember(academic, courses, now) { recentEntries(academic, courses, now) }
    val credits = academic.snapshot.credits

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                DesktopPageHeader(
                    title = "Más herramientas",
                    subtitle = "Promedios y consultor, más tus accesos del día a día",
                )
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Column(Modifier.weight(2.05f)) {
                        DesktopLabel("EXTRAS", color = palette.faint)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            ToolCard(
                                title = "Promedios",
                                chip = "Calcula y proyecta",
                                description =
                                    "Calcula tu promedio ponderado y simula notas para aprobar el semestre.",
                                icon = DeskIconKind.CALCULATOR,
                                tint = palette.accent,
                                enabled = true,
                                onClick = onAverages,
                                modifier = Modifier.weight(1f),
                            ) {
                                AveragesPreview(
                                    average,
                                    performance,
                                    gradesLoaded = grades != null,
                                    gradesFailed = grades?.isFailure == true,
                                )
                            }
                            if (ToolAvailability.CAMPUS_MAP) {
                                ToolCard(
                                    title = "Mapa AR",
                                    chip = "Campus UNJBG",
                                    description =
                                        "Ubica aulas, laboratorios y servicios del campus. La realidad aumentada se abre desde el celular.",
                                    icon = DeskIconKind.MAP_PIN,
                                    tint = palette.indigo,
                                    enabled = true,
                                    onClick = onMap,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    MapPreview()
                                }
                            } else {
                                // Sin mapa, el consultor sube a la primera fila para no dejar huecos.
                                ToolCard(
                                    title = "Consultor",
                                    chip = "Dudas UNJBG",
                                    description =
                                        "Resuelve tus dudas con los datos disponibles en tu cuenta.",
                                    icon = DeskIconKind.CHAT,
                                    tint = palette.info,
                                    enabled = true,
                                    onClick = onConsultant,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    ConsultantPreview()
                                }
                            }
                        }
                        if (ToolAvailability.CAMPUS_MAP) {
                            Spacer(Modifier.height(22.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(22.dp),
                            ) {
                                if (ToolAvailability.COMMUNITIES) {
                                    ToolCard(
                                        title = "Comunidades",
                                        chip = "Grupos de interés",
                                        description =
                                            "Únete a grupos de interés y conversa con compañeros de tu escuela.",
                                        icon = DeskIconKind.USERS,
                                        tint = palette.indigo,
                                        enabled = false,
                                        onClick = {},
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        CommunitiesPreview()
                                    }
                                }
                                ToolCard(
                                    title = "Consultor",
                                    chip = "Dudas UNJBG",
                                    description =
                                        "Resuelve tus dudas con los datos disponibles en tu cuenta.",
                                    icon = DeskIconKind.CHAT,
                                    tint = palette.info,
                                    enabled = true,
                                    onClick = onConsultant,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    ConsultantPreview()
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        ShortcutsCard(
                            gradeCourses = gradeList.size,
                            globalAttendance = globalAttendance,
                            creditsFraction = credits?.fraction,
                            todayClasses = todayClasses,
                            scheduleAvailable = academic.snapshot.classes != null,
                            onCourses = onCourses,
                            onCalendar = onCalendar,
                        )
                        Spacer(Modifier.height(16.dp))
                        RecentsCard(recents, now, onCourse)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            // Compacto: "05. Acceso rápido" (Figma 478:1524) se abre encima de la página actual
            // desde el shell, no como destino. Este camino solo cubre el caso de que la ventana se
            // encoja estando ya en Herramientas: el panel se dibuja sin cabecera y volver lo
            // cierra.
            QuickAccessSheet(
                recents = recents,
                onAverages = onAverages,
                onMap = onMap,
                onConsultant = onConsultant,
                onCourses = onCourses,
                onCalendar = onCalendar,
                onCourse = onCourse,
                onClose = onBack,
            )
        }
    }
}

@Composable
private fun SurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    DesktopCard(
        modifier = modifier,
        radius = 24.dp,
        padding = 20.dp,
        color = palette.panel,
        borderColor = palette.panelBorder,
        content = content,
    )
}

@Composable
private fun ToolCard(
    title: String,
    chip: String,
    description: String,
    icon: DeskIconKind,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(24.dp)
    val base =
        modifier
            .height(336.dp)
            .clip(shape)
            .background(palette.panel)
            .border(BorderStroke(1.dp, palette.panelBorder), shape)
    Column(
        base
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
            )
            .semantics {
                contentDescription =
                    if (enabled) "$title. $description" else "$title. $description Próximamente."
            }
            .padding(22.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(icon, Modifier.size(26.dp), tint)
            }
            Spacer(Modifier.weight(1f))
            if (enabled) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(palette.card).semantics {
                        contentDescription = "Abrir $title"
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    DeskIcon(DeskIconKind.ARROW_UP_RIGHT, Modifier.size(16.dp), palette.muted)
                }
            } else {
                DesktopBadge("Próximamente", color = palette.faint, background = palette.card)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                Modifier.weight(1f, fill = false),
                color = if (enabled) palette.strong else palette.muted,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DesktopBadge(chip, color = tint, background = tint.copy(alpha = 0.13f))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            description,
            color = palette.muted,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        preview()
    }
}

@Composable
private fun AveragesPreview(
    average: WeightedAverage,
    performance: List<org.basadrito.app.feature.dashboard.UnitPerformance>,
    gradesLoaded: Boolean,
    gradesFailed: Boolean,
) {
    val palette = LocalGlassPalette.current
    val values = performance.mapNotNull { it.u1 }
    Box(
        Modifier.fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Promedio ponderado",
                    color = palette.faint,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                )
                Text(
                    average.value?.let { decimalText(it) } ?: "—",
                    color = palette.strong,
                    fontSize = 30.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    DeskIcon(DeskIconKind.SPARKLES, Modifier.size(12.dp), palette.accent)
                    Text(
                        when {
                            average.value != null ->
                                "${average.gradedCourses} de ${average.totalCourses} cursos con nota"
                            !gradesLoaded -> "Consultando notas"
                            gradesFailed -> "Notas no disponibles"
                            else -> "Sin notas finales"
                        },
                        color = palette.accent,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.height(64.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                repeat(5) { index ->
                    val value = values.getOrNull(index)
                    val height =
                        value?.let { 12 + (it.coerceIn(0.0, 20.0) / 20.0 * 46).toInt() } ?: 16
                    Box(
                        Modifier.width(13.dp)
                            .height(height.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (value != null) desktopCourseAccent(index) else palette.track
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun MapPreview() {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val street = palette.panel
            drawRect(street, Offset(0f, size.height * 0.52f), Size(size.width, size.height * 0.10f))
            drawRect(street, Offset(size.width * 0.47f, 0f), Size(size.width * 0.08f, size.height))
            listOf(
                    Rect(0.05f, 0.14f, 0.34f, 0.30f),
                    Rect(0.61f, 0.14f, 0.31f, 0.30f),
                    Rect(0.05f, 0.68f, 0.34f, 0.24f),
                    Rect(0.61f, 0.68f, 0.31f, 0.24f),
                )
                .forEachIndexed { index, rect ->
                    drawRoundRect(
                        desktopCourseAccent(index).copy(alpha = 0.30f),
                        Offset(size.width * rect.x, size.height * rect.y),
                        Size(size.width * rect.w, size.height * rect.h),
                        CornerRadius(10.dp.toPx()),
                    )
                }
            val pin = Offset(size.width * 0.735f, size.height * 0.30f)
            drawCircle(palette.indigo.copy(alpha = 0.16f), 20.dp.toPx(), pin)
            drawCircle(palette.indigo, 11.dp.toPx(), pin)
            drawCircle(Color.White, 4.dp.toPx(), pin)
        }
        Row(
            Modifier.align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.panel)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            DeskIcon(DeskIconKind.SPARKLES, Modifier.size(11.dp), palette.indigo)
            Text(
                "Realidad aumentada",
                color = palette.muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private data class Rect(val x: Float, val y: Float, val w: Float, val h: Float)

@Composable
private fun CommunitiesPreview() {
    val palette = LocalGlassPalette.current
    Box(
        Modifier.fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .padding(14.dp)
    ) {
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) { index ->
                    Box(
                        Modifier.size(32.dp)
                            .clip(CircleShape)
                            .background(desktopCourseAccent(index).copy(alpha = 0.22f))
                            .border(BorderStroke(2.dp, palette.card), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        DeskIcon(DeskIconKind.USER, Modifier.size(15.dp), palette.muted)
                    }
                }
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(palette.track),
                    contentAlignment = Alignment.Center,
                ) {
                    DeskIcon(DeskIconKind.PLUS, Modifier.size(13.dp), palette.muted)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DesktopBadge(
                    "Ing. Informática",
                    color = palette.muted,
                    background = palette.track.copy(alpha = 0.5f),
                )
                DesktopBadge(
                    "Seguridad de la información",
                    color = palette.muted,
                    background = palette.track.copy(alpha = 0.5f),
                )
            }
        }
    }
}

@Composable
private fun ConsultantPreview() {
    val palette = LocalGlassPalette.current
    Column(
        Modifier.fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(12.dp))
                .background(palette.panel)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "¿Dónde veo mi horario de laboratorio?",
                color = palette.strong,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(14.dp), palette.info)
            Text(
                "Cursos › Horario · información de la app",
                color = palette.muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShortcutsCard(
    gradeCourses: Int,
    globalAttendance: Double?,
    creditsFraction: Double?,
    todayClasses: Int,
    scheduleAvailable: Boolean,
    onCourses: () -> Unit,
    onCalendar: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    SurfaceCard(Modifier.height(341.dp)) {
        Text(
            "Accesos directos",
            color = palette.strong,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShortcutTile(
                "Notas",
                if (gradeCourses > 0) "$gradeCourses cursos" else "Por unidad",
                DeskIconKind.CHART,
                palette.info,
                Modifier.weight(1f),
                onClick = onCourses,
            )
            ShortcutTile(
                "Asistencia",
                globalAttendance?.let { "${decimalText(it, 1)} % global" } ?: "Sin datos",
                DeskIconKind.CHECK_CIRCLE,
                palette.info,
                Modifier.weight(1f),
                onClick = onCourses,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShortcutTile(
                "Avance curricular",
                creditsFraction?.let { "${decimalText(it * 100, 1)} % de la malla" }
                    ?: "Sin datos de malla",
                DeskIconKind.TREND,
                palette.accent,
                Modifier.weight(1f),
                enabled = false,
                badge = "En preparación",
            )
            ShortcutTile(
                "Horario",
                when {
                    !scheduleAvailable -> "Horario sin datos"
                    todayClasses == 0 -> "Sin clases hoy"
                    todayClasses == 1 -> "1 clase hoy"
                    else -> "$todayClasses clases hoy"
                },
                DeskIconKind.CLOCK,
                palette.info,
                Modifier.weight(1f),
                onClick = onCalendar,
            )
        }
    }
}

@Composable
private fun ShortcutTile(
    title: String,
    subtitle: String,
    icon: DeskIconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: String? = null,
    onClick: () -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
            )
            .semantics {
                contentDescription =
                    if (enabled) "$title. $subtitle"
                    else "$title. $subtitle. No disponible todavía."
            }
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                DeskIcon(icon, Modifier.size(18.dp), if (enabled) tint else palette.faint)
            }
            if (badge != null) {
                Spacer(Modifier.weight(1f))
                DesktopBadge(
                    badge,
                    color = palette.faint,
                    background = palette.track.copy(alpha = 0.7f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            title,
            color = if (enabled) palette.strong else palette.muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            subtitle,
            color = palette.faint,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentsCard(recents: List<RecentEntry>, now: Instant, onCourse: (Int) -> Unit) {
    val palette = LocalGlassPalette.current
    val today = org.basadrito.app.domain.calendar.institutionDate(now.epochSeconds)
    SurfaceCard(Modifier.height(330.dp)) {
        Text(
            "Recientes",
            color = palette.strong,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        if (recents.isEmpty()) {
            DesktopEmpty("Aún no hay actividad reciente de tu horario o tus tareas.")
            Spacer(Modifier.weight(1f))
        } else {
            recents.forEachIndexed { index, entry ->
                if (index > 0) Spacer(Modifier.height(2.dp))
                RecentRow(
                    entry,
                    relativeDateLabel(entry.date, today),
                    palette,
                    onClick = entry.courseId?.let { id -> { onCourse(id) } },
                )
                if (index < recents.lastIndex) Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecentRow(
    entry: RecentEntry,
    label: String,
    palette: GlassPalette,
    onClick: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth()
            .height(50.dp)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (entry.kind == RecentKind.CLASS) palette.info.copy(alpha = 0.14f)
                    else palette.accent.copy(alpha = 0.12f)
                ),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(
                entry.icon,
                Modifier.size(18.dp),
                if (entry.kind == RecentKind.CLASS) palette.info else palette.accent,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                entry.title,
                color = palette.strong,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.detail,
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            label,
            color = palette.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 36.dp),
        )
    }
}
