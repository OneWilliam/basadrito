package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.courses.CourseSummary

internal fun courseSymbol(course: CourseSummary): DeskIconKind = courseSymbol(course.name, course.id)

internal fun courseSymbol(title: String, index: Int = title.hashCode()): DeskIconKind {
    val name = courseNameKey(title)
    return when {
        listOf("matemat", "calcul", "algebra", "fisica").any { it in name } ->
            DeskIconKind.CALCULATOR
        listOf("estad", "econom", "finanz").any { it in name } -> DeskIconKind.CHART
        listOf("program", "web", "software", "sistema", "informat").any { it in name } -> DeskIconKind.GRID
        listOf("ingles", "comunic", "idioma").any { it in name } -> DeskIconKind.CHAT
        "realidad virtual" in name -> DeskIconKind.VIDEO
        "investig" in name -> DeskIconKind.SEARCH
        "proyect" in name -> DeskIconKind.TARGET
        "dise" in name -> DeskIconKind.IMAGE
        "derecho" in name -> DeskIconKind.BOOK
        else ->
            listOf(
                DeskIconKind.LAYERS,
                DeskIconKind.BOOK,
                DeskIconKind.USERS,
                DeskIconKind.FILE_TEXT,
                DeskIconKind.SPARKLES,
                DeskIconKind.TREND,
            )[index.mod(6)]
    }
}

@Composable
internal fun CourseGlyph(course: CourseSummary, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val tint = listOf(colors.primary, colors.secondary, colors.tertiary)[course.id.mod(3)]
    IconTile(remember(course) { courseSymbol(course) }, tint, size)
}

@Composable
internal fun CourseOverview(
    tab: Int,
    select: (Int) -> Unit,
    pending: Int?,
    attendance: Double?,
    grade: String?,
    syllabus: Boolean,
    onSyllabus: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val entries =
        listOf(
            Triple(
                2,
                "Aula",
                pending?.let { if (it == 1) "1 pendiente" else "$it pendientes" } ?: "Aula virtual",
            ),
            Triple(1, "Asistencia", attendance?.let { academicNumber(it) + " %" } ?: "Sin datos"),
            Triple(0, "Notas", grade?.takeIf { it.isNotBlank() } ?: "Sin nota"),
        )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 720.dp
        val tight = maxWidth < 350.dp
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 10.dp),
        ) {
            entries.forEach { (index, title, detail) ->
                val active = tab == index
                val tint = if (active) colors.primary else colors.onSurface
                Row(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (active) colors.primaryContainer
                            else colors.surfaceVariant.copy(alpha = .55f)
                        )
                        .then(
                            if (active)
                                Modifier.border(
                                    1.dp,
                                    colors.primary.copy(alpha = .55f),
                                    RoundedCornerShape(16.dp),
                                )
                            else Modifier
                        )
                        .selectable(active, role = Role.Tab) { select(index) }
                        .heightIn(min = 68.dp)
                        .padding(horizontal = if (wide) 16.dp else 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (wide) Arrangement.Start else Arrangement.Center,
                ) {
                    if (wide) {
                        DeskIcon(
                            listOf(
                                DeskIconKind.CHART,
                                DeskIconKind.CHECK_CIRCLE,
                                DeskIconKind.LAYERS,
                            )[index],
                            Modifier.size(22.dp),
                            tint,
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(
                        horizontalAlignment =
                            if (wide) Alignment.Start else Alignment.CenterHorizontally
                    ) {
                        Text(
                            title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (tight) 12.sp else 14.sp,
                            color = tint,
                        )
                        Text(
                            detail,
                            fontSize = if (tight) 11.sp else 12.sp,
                            color = if (active) tint else colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (wide && syllabus)
                TextButton(onSyllabus) {
                    DeskIcon(DeskIconKind.FILE_TEXT, Modifier.size(18.dp), colors.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Sílabo")
                }
        }
    }
}

@Composable
internal fun LoadingLines() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(.84f, .62f).forEach { width ->
            Spacer(
                Modifier.fillMaxWidth(width)
                    .height(12.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .10f), CircleShape)
            )
        }
    }
}

@Composable
internal fun LoadingRows(count: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(
                    Modifier.size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                )
                LoadingLines()
            }
        }
    }
}

@Composable
internal fun CourseSkeleton() {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 980.dp) 3 else if (maxWidth >= 720.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(columns) {
                        Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                LoadingRows(1)
                                LoadingLines()
                                Spacer(
                                    Modifier.fillMaxWidth()
                                        .height(5.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            CircleShape,
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
