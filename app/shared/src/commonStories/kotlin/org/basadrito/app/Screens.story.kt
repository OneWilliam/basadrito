package org.basadrito.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.basadrito.app.feature.auth.AuthUiState
import org.basadrito.app.feature.auth.LoginScreen
import org.basadrito.app.feature.averages.AveragesScreen
import org.basadrito.app.feature.dashboard.DashboardScreen
import org.basadrito.app.feature.onboarding.OnboardingScreen
import org.jetbrains.compose.storytale.story

/** Pantalla de Cursos compartida; crece a cuadrícula de escritorio a 840 dp. */
val `CursosScreen` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        val isLoading by parameter(false)
        StoryGallery(dark) {
            DashboardScreen(
                courses = sampleCourses,
                isLoading = isLoading,
                errorMessage = null,
                onRetry = {},
                academic = sampleFeed,
                grades = sampleGrades,
                onCourse = {},
            )
        }
    }

/** Formulario real de Moodle e Intranet; layout de escritorio a 760 dp. */
val `LoginScreen` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        StoryGallery(dark) {
            var username by remember { mutableStateOf("202112345") }
            var moodle by remember { mutableStateOf("") }
            var intranet by remember { mutableStateOf("") }
            LoginScreen(
                state =
                    AuthUiState(
                        username = username,
                        moodlePassword = moodle,
                        intranetPassword = intranet,
                    ),
                onUsernameChange = { username = it },
                onMoodlePasswordChange = { moodle = it },
                onIntranetPasswordChange = { intranet = it },
                onLogin = {},
            )
        }
    }

/** Onboarding con knob de paso. */
val `Onboarding` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        val step by parameter(0)
        StoryGallery(dark) {
            OnboardingScreen(step = step.coerceIn(0, 2), onNext = {}, onBack = {})
        }
    }

/** Promedios por curso y meta; es una vista de escritorio. */
val `Promedios` by
    story(group = "Pantallas") {
        val dark by parameter(false)
        StoryGallery(dark) {
            AveragesScreen(
                courses = sampleCourses,
                grades = sampleGrades,
                onBack = {},
                onCourseTarget = {},
            )
        }
    }
