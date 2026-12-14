package org.basadrito.app.di

import org.basadrito.app.designsystem.AppearancePreferences
import org.basadrito.app.designsystem.MemoryAppearancePreferences
import org.basadrito.app.domain.academic.AcademicRepository
import org.basadrito.app.domain.academic.AssignmentSubmissionRepository
import org.basadrito.app.domain.academic.NoAcademicRepository
import org.basadrito.app.domain.academic.NoAssignmentSubmissionRepository
import org.basadrito.app.domain.auth.AuthRepository
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.domain.courses.CoursesRepository
import org.basadrito.app.domain.diagnostics.Diagnostics
import org.basadrito.app.domain.diagnostics.NoDiagnostics
import org.basadrito.app.feature.auth.AuthViewModel
import org.basadrito.app.feature.calendar.CalendarViewModel
import org.basadrito.app.feature.dashboard.DashboardViewModel
import org.basadrito.app.feature.onboarding.MemoryOnboardingPreferences
import org.basadrito.app.feature.onboarding.OnboardingPreferences
import org.basadrito.app.feature.onboarding.OnboardingViewModel

class AppContainer(
    private val authRepository: AuthRepository,
    private val coursesRepository: CoursesRepository,
    internal val onboardingPreferences: OnboardingPreferences = MemoryOnboardingPreferences(),
    val appearance: AppearancePreferences = MemoryAppearancePreferences(),
    private val academicRepository: AcademicRepository = NoAcademicRepository,
    private val personalRepository: PersonalAgendaRepository = NoPersonalAgendaRepository,
    private val calendarRepository: CalendarRepository = NoCalendarRepository,
    private val submissions: AssignmentSubmissionRepository = NoAssignmentSubmissionRepository,
    private val diagnostics: Diagnostics = NoDiagnostics,
) {
    fun createOnboardingViewModel() = OnboardingViewModel(onboardingPreferences)

    fun createAuthViewModel(): AuthViewModel {
        return AuthViewModel(authRepository)
    }

    internal fun messages(account: String) = academicRepository.messages(account)

    fun createDashboardViewModel(): DashboardViewModel =
        DashboardViewModel(
            coursesRepository,
            academic = academicRepository,
            personal = personalRepository,
            submissions = submissions,
            diagnostics = diagnostics,
        )

    fun createCalendarViewModel() = CalendarViewModel(calendarRepository, personalRepository)
}
