package org.basadrito.app

import androidx.compose.runtime.getValue
import kotlin.time.Clock
import org.basadrito.app.designsystem.MoodleTaskWarnings
import org.basadrito.app.feature.dashboard.CourseCard
import org.basadrito.app.feature.dashboard.HomeDesktop
import org.jetbrains.compose.storytale.story

/** Home de escritorio del diseño "03 - Home v2" con datos de ejemplo. */
val `HomeDesktop` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        StoryGallery(dark) {
            HomeDesktop(
                name = "Bruno",
                feed = sampleFeed,
                courses = sampleCourses,
                grades = sampleGrades,
                now = Clock.System.now(),
                onCourses = {},
                onCalendar = {},
                onRefresh = {},
                canRefresh = true,
            )
        }
    }

/** Tarjeta de curso compacta, como aparece en la barra de Inicio. */
val `CourseCard` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        val index by parameter(0)
        StoryGallery(dark) {
            CourseCard(
                course = sampleCourses[index.coerceIn(0, sampleCourses.lastIndex)],
                index = index.coerceIn(0, sampleCourses.lastIndex),
                academic = sampleFeed.snapshot,
                allCourses = sampleCourses,
                onClick = {},
            )
        }
    }

/** Aviso de tareas con estado parcial de descarga. */
val `MoodleTaskWarnings` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        val partial by parameter(false)
        StoryGallery(dark) {
            MoodleTaskWarnings(partial = partial)
        }
    }
