package org.basadrito.app

import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.AcademicFeed
import org.basadrito.app.domain.academic.AcademicSnapshot
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.CourseAttendance
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.CourseGradeUnit
import org.basadrito.app.domain.academic.CreditProgress
import org.basadrito.app.domain.academic.SubmissionState
import org.basadrito.app.domain.courses.CourseSummary

/** Datos de ejemplo para los stories; sin red ni sesión real. */
val sampleCourses =
    listOf(
        CourseSummary(1, "Cálculo I", "MAT101"),
        CourseSummary(2, "Programación II", "CCI202"),
        CourseSummary(3, "Estadística Aplicada", "EST201"),
        CourseSummary(4, "Ecuaciones Diferenciales", "MAT204"),
    )

val sampleClasses =
    listOf(
        AcademicClass(
            "MAT101",
            "Aula 201",
            "Jueves",
            "08:00",
            "09:40",
            "2026-11-26T13:00:00Z",
            "2026-11-26T14:40:00Z",
        ),
        AcademicClass(
            "CCI202",
            "Lab. Cómputo 2",
            "Jueves",
            "10:00",
            "11:40",
            "2026-11-26T15:00:00Z",
            "2026-11-26T16:40:00Z",
        ),
        AcademicClass(
            "EST201",
            "Aula 105",
            "Viernes",
            "08:00",
            "09:40",
            "2026-11-27T13:00:00Z",
            "2026-11-27T14:40:00Z",
        ),
    )

val sampleFeed =
    AcademicFeed(
        snapshot =
            AcademicSnapshot(
                credits = CreditProgress(124.0, 210.0),
                classes = sampleClasses,
                attendance =
                    listOf(
                        CourseAttendance("MAT101", 19, 20),
                        CourseAttendance("CCI202", 16, 20),
                        CourseAttendance("EST201", 18, 21),
                    ),
                teachers =
                    mapOf(
                        1 to "Ing. Rodríguez",
                        2 to "Mg. Flores",
                        3 to "Dr. Mamani",
                        4 to "Ing. Condori",
                    ),
                tasks =
                    listOf(
                        AcademicTask(
                            10,
                            1,
                            "Práctica calificada 3",
                            1793268000L,
                            null,
                            SubmissionState.NEW,
                            false,
                        ),
                        AcademicTask(
                            11,
                            2,
                            "Proyecto final - avance",
                            1793530400L,
                            null,
                            SubmissionState.DRAFT,
                            false,
                        ),
                        AcademicTask(
                            12,
                            3,
                            "Cuestionario Moodle",
                            null,
                            null,
                            SubmissionState.UNKNOWN,
                            null,
                        ),
                    ),
            )
    )

val sampleGradeUnits =
    listOf(
        CourseGradeUnit("UNIDAD 1", "13", "12", 60, "14", 40, "—", 0),
        CourseGradeUnit("UNIDAD 2", "15", "14", 60, "16", 40, "—", 0),
        CourseGradeUnit("UNIDAD 3", "11", "10", 60, "13", 40, "—", 0),
    )

val sampleGrades =
    Result.success(
        listOf(
            CourseGradeDetail("Cálculo I", "A", "4", "(EC+ED)/2", sampleGradeUnits, "13"),
            CourseGradeDetail("Programación II", "B", "4", "(EC+ED)/2", sampleGradeUnits, "15"),
            CourseGradeDetail(
                "Estadística Aplicada",
                "A",
                "3",
                "(EC+ED)/2",
                sampleGradeUnits,
                "12",
            ),
            CourseGradeDetail(
                "Ecuaciones Diferenciales",
                "C",
                "4",
                "(EC+ED)/2",
                sampleGradeUnits,
                "11",
            ),
        )
    )
