package org.basadrito.app

import kotlin.time.Instant
import org.basadrito.app.feature.tools.ConsultantScreen
import org.jetbrains.compose.storytale.story

/** Consultor con mascota: inicio con acciones, escucha y chat sobre datos de ejemplo. */
val `Consultor` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        StoryGallery(dark) {
            ConsultantScreen(
                courses = sampleCourses,
                academic = sampleFeed,
                grades = sampleGrades,
                now = Instant.fromEpochSeconds(1793188800L),
                onBack = {},
            )
        }
    }
