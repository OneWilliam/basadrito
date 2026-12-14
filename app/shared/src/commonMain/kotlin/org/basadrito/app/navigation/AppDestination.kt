package org.basadrito.app.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Only implemented screens are restorable destinations. No account secrets belong in a route. */
@Serializable
sealed interface AppDestination : NavKey {
    @Serializable data object Home : AppDestination

    @Serializable data object Courses : AppDestination

    @Serializable
    data class CourseDetail(val courseId: Int, val taskId: Int? = null, val sectionIndex: Int = 0) :
        AppDestination

    @Serializable data object Settings : AppDestination

    @Serializable data object Calendar : AppDestination

    @Serializable data object Tools : AppDestination

    @Serializable data object Averages : AppDestination

    @Serializable data class CourseTarget(val courseId: Int) : AppDestination

    @Serializable data object CampusMap : AppDestination

    @Serializable data object Consultant : AppDestination
}

/** A future sidebar can consume these same sections without changing the stack. */
internal enum class MainSection(val label: String, val destination: AppDestination?) {
    HOME("Inicio", AppDestination.Home),
    COURSES("Cursos", AppDestination.Courses),
    TOOLS("Herramientas", AppDestination.Tools),
    CALENDAR("Calendario", AppDestination.Calendar),
    SETTINGS("Ajustes", AppDestination.Settings),
}

/** Etiqueta breve para el botón de volver de la cabecera de escritorio. */
internal fun AppDestination.label(): String =
    when (this) {
        AppDestination.Home -> "Inicio"
        AppDestination.Courses -> "Cursos"
        is AppDestination.CourseDetail -> "Curso"
        AppDestination.Settings -> "Ajustes"
        AppDestination.Calendar -> "Calendario"
        AppDestination.Tools -> "Herramientas"
        AppDestination.Averages -> "Promedios"
        is AppDestination.CourseTarget -> "Meta del curso"
        AppDestination.CampusMap -> "Mapa del campus"
        AppDestination.Consultant -> "Consultor"
    }
