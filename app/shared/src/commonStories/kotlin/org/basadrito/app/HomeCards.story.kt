package org.basadrito.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import org.basadrito.app.feature.dashboard.AttendanceCard
import org.basadrito.app.feature.dashboard.AttendanceSummary
import org.basadrito.app.feature.dashboard.AverageCard
import org.basadrito.app.feature.dashboard.CreditCard
import org.basadrito.app.feature.dashboard.GradesCard
import org.basadrito.app.feature.dashboard.PendingCard
import org.basadrito.app.feature.dashboard.TodayClassesCard
import org.basadrito.app.feature.dashboard.UnitCard
import org.basadrito.app.feature.dashboard.UnitPerformance
import org.basadrito.app.feature.dashboard.WeekCard
import org.jetbrains.compose.storytale.story

private val samplePoints =
    listOf(
        UnitPerformance("Cálculo I", 13.0, 15.0),
        UnitPerformance("Programación II", 14.0, 16.0),
        UnitPerformance("Estadística Aplicada", 11.0, 12.5),
        UnitPerformance("Ecuaciones Diferenciales", 10.0, null),
    )

private val sampleAttendance =
    listOf(
        AttendanceSummary("Cálculo I", 95.0, 19, 20),
        AttendanceSummary("Programación II", 80.0, 16, 20),
        AttendanceSummary("Estadística Aplicada", 85.7, 18, 21),
    )

/** Tarjeta de avance curricular con anillo y leyenda. */
val `TarjetaCreditos` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        val withData by parameter(true)
        StoryGallery(dark) {
            CreditCard(
                credits =
                    if (withData) org.basadrito.app.domain.academic.CreditProgress(124.0, 210.0)
                    else null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

/** Tarjeta de semana académica; `null` = sin fechas del período. */
val `TarjetaSemana` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            WeekCard(week = 13 to 17, period = "2026-II", modifier = Modifier.fillMaxWidth())
        }
    }

/** Notas por curso con el gráfico de líneas por unidad. */
val `TarjetaNotas` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            GradesCard(
                grades = sampleGrades,
                points = samplePoints,
                period = "2026-II",
                modifier = Modifier.fillMaxWidth().height(280.dp),
            )
        }
    }

/** Tarjeta de una unidad: nota grande, estado y barras EC/ED. */
val `TarjetaUnidad` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            UnitCard(
                title = "Nota de Unidad 1",
                value = 13.0,
                unit = sampleGradeUnits.first(),
                course = "Cálculo I",
                closed = false,
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        }
    }

/** Promedio ponderado del semestre con delta y sparkline. */
val `TarjetaPromedio` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            AverageCard(
                average = 13.25,
                unitOneAverage = 12.5,
                delta = 0.75,
                modifier = Modifier.fillMaxWidth().height(200.dp),
            )
        }
    }

/** Asistencia por curso con global en la cabecera. */
val `TarjetaAsistencia` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            AttendanceCard(
                rows = sampleAttendance,
                global = 86.4,
                hasData = true,
                modifier = Modifier.fillMaxWidth().height(220.dp),
            )
        }
    }

/** Clases de hoy con la clase en foco y el resto de la agenda. */
val `TarjetaClasesHoy` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            TodayClassesCard(
                date = "2026-11-26",
                period = "2026-II",
                classes = sampleClasses,
                hasSchedule = true,
                focus = sampleClasses.first(),
                now = Clock.System.now(),
                modifier = Modifier.fillMaxWidth().height(350.dp),
            )
        }
    }

/** Pendientes de Moodle, Intranet y universidad con filtro propio. */
val `TarjetaPendientes` by
    story(group = "Cards Home") {
        val dark by parameter(false)
        StoryGallery(dark) {
            PendingCard(
                tasks = sampleFeed.snapshot.tasks.orEmpty(),
                tasksKnown = true,
                partial = false,
                courses = sampleCourses,
                classRow = sampleClasses.first(),
                now = Clock.System.now(),
                onCalendar = {},
                modifier = Modifier.fillMaxWidth().height(356.dp),
            )
        }
    }
