package org.basadrito.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.di.AppContainer
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.feature.auth.AuthViewModel
import org.basadrito.app.feature.auth.SessionRecoveryScreen
import org.basadrito.app.feature.onboarding.OnboardingScreen
import org.basadrito.app.feature.onboarding.OnboardingViewModel
import org.basadrito.app.navigation.AppNavigation

@Composable
fun App(
    container: AppContainer,
    onDarkChanged: (Boolean) -> Unit = {},
    saveCourseFile: org.basadrito.app.domain.academic.CourseFileSaver? = null,
    openCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)? =
        null,
    discardCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)? =
        null,
    selectAssignmentFile: (suspend () -> org.basadrito.app.domain.academic.AssignmentUploadFile?)? =
        null,
    systemNotifications: org.basadrito.app.notifications.SystemNotifications? = null,
    intranetEvaluationContent:
        (@Composable
        (onConfirmed: (PortalAccess) -> Unit, onSignOut: () -> Unit) -> Unit)? =
        null,
) {
    val onboarding: OnboardingViewModel = viewModel { container.createOnboardingViewModel() }
    val onboardingStep by onboarding.step.collectAsStateWithLifecycle()
    val auth: AuthViewModel = viewModel { container.createAuthViewModel() }
    val state by auth.state.collectAsStateWithLifecycle()
    val themeMode by container.appearance.mode.collectAsStateWithLifecycle()
    val backgroundGradient by container.appearance.backgroundGradient.collectAsStateWithLifecycle()
    BasadritoTheme(themeMode, onDarkChanged, container.appearance) {
        if (onboardingStep != OnboardingViewModel.COMPLETE) {
            OnboardingScreen(onboardingStep, onboarding::next, onboarding::back)
            return@BasadritoTheme
        }
        if (state.isRestoring) {
            SessionRecoveryScreen(
                state,
                { auth.restoreSession() },
                {
                    systemNotifications?.clear()
                    auth.signOut()
                },
            )
            return@BasadritoTheme
        }
        if (state.access?.intranetRequirement != null) {
            if (intranetEvaluationContent != null) {
                intranetEvaluationContent(auth::acceptConfirmedIntranetAccess) {
                    systemNotifications?.clear()
                    auth.signOut()
                }
            } else {
                val uriHandler = LocalUriHandler.current
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text("Evaluación docente pendiente") },
                    text = {
                        Text("Completa la evaluación en la Intranet y vuelve a iniciar sesión.")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                uriHandler.openUri(
                                    "https://intranet.unjbg.edu.pe/alumno/evaluacion-docente"
                                )
                            }
                        ) {
                            Text("Abrir en navegador")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                systemNotifications?.clear()
                                auth.signOut()
                            }
                        ) {
                            Text("Volver al login")
                        }
                    },
                )
            }
            return@BasadritoTheme
        }
        val account = state.access?.accountId?.value
        if (account != null)
            org.basadrito.app.feature.settings.ReleaseWelcome(container.onboardingPreferences)
        val messages =
            androidx.compose.runtime.remember(container, account, state.access?.mode) {
                account?.let { container.messages(it) }
            }
        androidx.compose.runtime.CompositionLocalProvider(
            org.basadrito.app.feature.dashboard.LocalMessages provides messages
        ) {
            AppNavigation(
                state = state,
                onUsernameChange = auth::setUsername,
                onMoodlePasswordChange = auth::setMoodlePassword,
                onIntranetPasswordChange = auth::setIntranetPassword,
                onSignIn = { auth.signIn() },
                createDashboardViewModel = container::createDashboardViewModel,
                onSignOut = {
                    systemNotifications?.clear()
                    auth.signOut()
                },
                themeMode = themeMode,
                onThemeChange = container.appearance::setMode,
                backgroundGradient = backgroundGradient,
                onBackgroundGradientChange = container.appearance::setBackgroundGradient,
                onReconnect = { auth.restoreSession() },
                createCalendarViewModel = container::createCalendarViewModel,
                saveCourseFile = saveCourseFile,
                openCourseFile = openCourseFile,
                discardCourseFile = discardCourseFile,
                selectAssignmentFile = selectAssignmentFile,
                systemNotifications = systemNotifications,
                onLoadAccounts = auth::loadLocalAccounts,
                onSwitchAccount = { account ->
                    systemNotifications?.clear()
                    auth.switchAccount(account)
                },
                onDeleteAccount = {
                    systemNotifications?.clear()
                    auth.deleteCurrentAccountData()
                },
            )
        }
    }
}
