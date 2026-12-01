package org.basadrito.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.designsystem.LocalDarkAppearance
import org.basadrito.app.designsystem.LocalNotificationCenter
import org.basadrito.app.designsystem.NotificationCenter
import org.basadrito.app.designsystem.ThemeMode
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.feature.auth.AuthUiState
import org.basadrito.app.feature.auth.LoginScreen
import org.basadrito.app.feature.averages.AveragesScreen
import org.basadrito.app.feature.averages.CourseTargetScreen
import org.basadrito.app.feature.calendar.CalendarRoute
import org.basadrito.app.feature.calendar.CalendarViewModel
import org.basadrito.app.feature.dashboard.CourseDetailRoute
import org.basadrito.app.feature.dashboard.DashboardRoute
import org.basadrito.app.feature.dashboard.DashboardViewModel
import org.basadrito.app.feature.dashboard.HomeNotifications
import org.basadrito.app.feature.dashboard.HomeRoute
import org.basadrito.app.feature.dashboard.homeNotices
import org.basadrito.app.feature.settings.SettingsScreen
import org.basadrito.app.feature.tools.CampusMapScreen
import org.basadrito.app.feature.tools.ConsultantScreen
import org.basadrito.app.feature.tools.QuickAccessSheet
import org.basadrito.app.feature.tools.ToolsScreen
import org.basadrito.app.feature.tools.recentEntries
import org.basadrito.app.notifications.ReminderDelivery
import org.basadrito.app.notifications.SystemNotifications

// Los serializadores explícitos también funcionan en destinos que no son JVM, sin reflexión de
// rutas.
private val routeConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(AppDestination.Home::class, AppDestination.Home.serializer())
            subclass(AppDestination.Courses::class, AppDestination.Courses.serializer())
            subclass(AppDestination.CourseDetail::class, AppDestination.CourseDetail.serializer())
            subclass(AppDestination.Settings::class, AppDestination.Settings.serializer())
            subclass(AppDestination.Calendar::class, AppDestination.Calendar.serializer())
            subclass(AppDestination.Tools::class, AppDestination.Tools.serializer())
            subclass(AppDestination.Averages::class, AppDestination.Averages.serializer())
            subclass(AppDestination.CourseTarget::class, AppDestination.CourseTarget.serializer())
            subclass(AppDestination.CampusMap::class, AppDestination.CampusMap.serializer())
            subclass(AppDestination.Consultant::class, AppDestination.Consultant.serializer())
        }
    }
}

/** Authentication is authoritative: a saved navigation stack never grants access. */
@Composable
fun AppNavigation(
    state: AuthUiState,
    onUsernameChange: (String) -> Unit,
    onMoodlePasswordChange: (String) -> Unit,
    onIntranetPasswordChange: (String) -> Unit,
    onSignIn: () -> Unit,
    createDashboardViewModel: () -> DashboardViewModel,
    onSignOut: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeChange: (ThemeMode) -> Unit = {},
    backgroundGradient: Boolean = false,
    onBackgroundGradientChange: (Boolean) -> Unit = {},
    onReconnect: () -> Unit = {},
    createCalendarViewModel: () -> CalendarViewModel = { CalendarViewModel() },
    saveCourseFile: org.basadrito.app.domain.academic.CourseFileSaver? = null,
    openCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)? =
        null,
    discardCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)? =
        null,
    selectAssignmentFile: (suspend () -> org.basadrito.app.domain.academic.AssignmentUploadFile?)? =
        null,
    systemNotifications: SystemNotifications? = null,
    onLoadAccounts: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onDeleteAccount: () -> Unit = {},
) {
    val access = state.access
    if (access == null) {
        if (!state.isRestoring)
            LoginScreen(
                state,
                onUsernameChange,
                onMoodlePasswordChange,
                onIntranetPasswordChange,
                onSignIn,
            )
        return
    }
    if (!canShowAcademicNavigation(state)) return
    key(access.accountId.value) {
        AcademicNavigation(
            access,
            state,
            createDashboardViewModel,
            onSignOut,
            themeMode,
            onThemeChange,
            backgroundGradient,
            onBackgroundGradientChange,
            onReconnect,
            createCalendarViewModel,
            saveCourseFile,
            openCourseFile,
            discardCourseFile,
            selectAssignmentFile,
            onLoadAccounts,
            onSwitchAccount,
            onDeleteAccount,
            systemNotifications,
        )
    }
}

@Composable
private fun AcademicNavigation(
    access: PortalAccess,
    authState: AuthUiState,
    createDashboardViewModel: () -> DashboardViewModel,
    onSignOut: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    backgroundGradient: Boolean,
    onBackgroundGradientChange: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    createCalendarViewModel: () -> CalendarViewModel,
    saveCourseFile: org.basadrito.app.domain.academic.CourseFileSaver?,
    openCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)?,
    discardCourseFile:
        (suspend (String, Int, org.basadrito.app.domain.academic.DownloadedCourseFile) -> Unit)?,
    selectAssignmentFile: (suspend () -> org.basadrito.app.domain.academic.AssignmentUploadFile?)?,
    onLoadAccounts: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onDeleteAccount: () -> Unit,
    systemNotifications: SystemNotifications?,
) {
    val backStack = rememberNavBackStack(routeConfiguration, AppDestination.Home)
    val navigator = remember(backStack) { AppNavigator(backStack) }
    val backDestination = backStack.getOrNull(backStack.lastIndex - 1) as? AppDestination
    val notifications = remember { NotificationCenter() }
    val notificationModel: DashboardViewModel =
        viewModel(key = "academic-notifications:${access.accountId.value}") {
            createDashboardViewModel()
        }
    val academic by notificationModel.academicState.collectAsStateWithLifecycle()
    val newTasks by notificationModel.newTasks.collectAsStateWithLifecycle()
    val courseState by notificationModel.state.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = Clock.System.now()
        }
    }
    val notices =
        remember(academic, courseState, now) {
            homeNotices(academic, courseState.courses, now) +
                buildList {
                    if (courseState.errorMessage != null || courseState.refreshFailed)
                        add(
                            HomeNotice(
                                "sync:courses",
                                "No se pudieron actualizar los cursos",
                                "Se conserva la información disponible.",
                                false,
                            )
                        )
                    if (courseState.cacheWarning != null)
                        add(
                            HomeNotice(
                                "sync:course-storage",
                                "No se pudo actualizar la copia de cursos",
                                "Revisa la disponibilidad de almacenamiento.",
                                false,
                            )
                        )
                }
        }
    LaunchedEffect(notices) { notifications.publish("academic", notices) }
    val delivery =
        remember(access.accountId, systemNotifications) {
            systemNotifications?.let { ReminderDelivery(access.accountId.value, it) }
        }
    LaunchedEffect(notices, delivery) {
        notices
            .filter { it.id.startsWith("task:") || it.id.startsWith("class:") }
            .forEach { delivery?.deliver(it.id, it.title, it.detail) }
    }
    LaunchedEffect(newTasks, systemNotifications, access.accountId, now) {
        newTasks.forEach { task ->
            if (
                systemNotifications?.show(
                    access.accountId.value,
                    "new-task:${task.id}",
                    "Nueva tarea",
                    task.name,
                ) == true
            ) {
                notificationModel.acknowledgeNewTask(access.accountId.value, task.id).onFailure {
                    notificationModel.report(
                        org.basadrito.app.domain.diagnostics.DiagnosticOperation
                            .NOTIFICATION_DELIVERY,
                        it,
                    )
                }
            }
        }
    }
    LaunchedEffect(systemNotifications, access.accountId, access.mode) {
        if (
            systemNotifications?.refreshWhileRunning == true &&
                access.mode != org.basadrito.app.domain.auth.AccessMode.LOCAL_ONLY
        ) {
            while (true) {
                delay(15 * 60_000L)
                notificationModel.loadCourses()
            }
        }
    }
    CompositionLocalProvider(LocalNotificationCenter provides notifications) {
        val darkAppearance = LocalDarkAppearance.current
        // "Acceso rápido" no es un destino: se abre encima de la página actual y no toca la pila,
        // así que al cerrarlo se vuelve exactamente a la página en la que estabas.
        var toolsOpen by remember { mutableStateOf(false) }
        // Dos filas, como el diseño; el resto de la actividad vive en el panel de Recientes del
        // dashboard.
        val recentTools =
            remember(academic, courseState.courses, now) {
                recentEntries(academic, courseState.courses, now, limit = 2)
            }
        if (notifications.open)
            HomeNotifications(
                notifications.notices,
                notifications.read,
                { notifications.read = it },
                { notifications.open = false },
            )
        MainNavigationScaffold(
            navigator.current,
            navigator::select,
            onProfile = { navigator.select(MainSection.SETTINGS) },
            onSearch = { navigator.select(MainSection.COURSES) },
            onThemeToggle = {
                onThemeChange(if (darkAppearance) ThemeMode.LIGHT else ThemeMode.DARK)
            },
            onThemeSelected = { dark ->
                onThemeChange(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
            },
            onSignOut = {
                navigator.reset()
                onSignOut()
            },
            profileName = access.student.fullName.trim(),
            profileInitials =
                access.student.fullName
                    .trim()
                    .split(Regex("\\s+"))
                    .filter(String::isNotBlank)
                    .take(2)
                    .mapNotNull { it.firstOrNull()?.uppercase() }
                    .joinToString(""),
            accounts = authState.localAccounts,
            currentAccountId = access.accountId.value,
            onSwitchAccount = onSwitchAccount,
            onBack = if (backStack.size > 1) navigator::back else null,
            backLabel = backDestination?.label(),
            backgroundGradient = backgroundGradient,
            toolsOpen = toolsOpen,
            onToolsOpen = { toolsOpen = true },
            onToolsClose = { toolsOpen = false },
            toolsSheet = {
                QuickAccessSheet(
                    recents = recentTools,
                    onAverages = {
                        toolsOpen = false
                        navigator.open(AppDestination.Averages)
                    },
                    onMap = {
                        toolsOpen = false
                        navigator.open(AppDestination.CampusMap)
                    },
                    onConsultant = {
                        toolsOpen = false
                        navigator.open(AppDestination.Consultant)
                    },
                    onCourses = {
                        toolsOpen = false
                        navigator.select(MainSection.COURSES)
                    },
                    onCalendar = {
                        toolsOpen = false
                        navigator.select(MainSection.CALENDAR)
                    },
                    onCourse = { courseId ->
                        toolsOpen = false
                        navigator.openCourse(courseId)
                    },
                    onClose = { toolsOpen = false },
                )
            },
        ) {
            NavDisplay(
                backStack = backStack,
                onBack = navigator::back,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 18 }) togetherWith
                        fadeOut(tween(120))
                },
                popTransitionSpec = {
                    fadeIn(tween(140)) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(170)) { it / 18 })
                },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider =
                    entryProvider {
                        entry<AppDestination.Home> {
                            HomeRoute(
                                access,
                                createDashboardViewModel,
                                onCourses = { navigator.select(MainSection.COURSES) },
                                onCalendar = { navigator.select(MainSection.CALENDAR) },
                            )
                        }
                        entry<AppDestination.Courses> {
                            DashboardRoute(
                                access,
                                createDashboardViewModel,
                                navigator::back,
                                navigator::openCourse,
                            )
                        }
                        entry<AppDestination.CourseDetail> { destination ->
                            CourseDetailRoute(
                                destination.courseId,
                                createDashboardViewModel,
                                navigator::back,
                                access.accountId.value,
                                saveCourseFile,
                                openCourseFile,
                                discardCourseFile,
                                selectAssignmentFile,
                                onSimulate = { courseId ->
                                    navigator.open(AppDestination.CourseTarget(courseId))
                                },
                            )
                        }
                        entry<AppDestination.Calendar> {
                            CalendarRoute(createCalendarViewModel, navigator::back)
                        }
                        entry<AppDestination.Tools> {
                            val grades by notificationModel.grades.collectAsStateWithLifecycle()
                            LaunchedEffect(courseState.courses, courseState.updatedAtMillis) {
                                if (courseState.courses.isNotEmpty())
                                    notificationModel.loadGrades(courseState.courses)
                            }
                            ToolsScreen(
                                courseState.courses,
                                academic,
                                grades,
                                now,
                                onAverages = { navigator.open(AppDestination.Averages) },
                                onMap = { navigator.open(AppDestination.CampusMap) },
                                onConsultant = { navigator.open(AppDestination.Consultant) },
                                onCourses = { navigator.select(MainSection.COURSES) },
                                onCalendar = { navigator.select(MainSection.CALENDAR) },
                                onCourse = navigator::openCourse,
                                onBack = navigator::back,
                            )
                        }
                        entry<AppDestination.Averages> {
                            val grades by notificationModel.grades.collectAsStateWithLifecycle()
                            LaunchedEffect(courseState.courses, courseState.updatedAtMillis) {
                                if (courseState.courses.isNotEmpty())
                                    notificationModel.loadGrades(courseState.courses)
                            }
                            AveragesScreen(
                                courseState.courses,
                                grades,
                                navigator::back,
                                onCourseTarget = { courseId ->
                                    navigator.open(AppDestination.CourseTarget(courseId))
                                },
                            )
                        }
                        entry<AppDestination.CourseTarget> { destination ->
                            val grades by notificationModel.grades.collectAsStateWithLifecycle()
                            LaunchedEffect(courseState.courses, courseState.updatedAtMillis) {
                                if (courseState.courses.isNotEmpty())
                                    notificationModel.loadGrades(courseState.courses)
                            }
                            CourseTargetScreen(
                                destination.courseId,
                                courseState.courses,
                                grades,
                                navigator::back,
                                onOpenCourse = navigator::openCourse,
                            )
                        }
                        entry<AppDestination.CampusMap> {
                            CampusMapScreen(courseState.courses, academic, now, navigator::back)
                        }
                        entry<AppDestination.Consultant> {
                            val grades by notificationModel.grades.collectAsStateWithLifecycle()
                            LaunchedEffect(courseState.courses, courseState.updatedAtMillis) {
                                if (courseState.courses.isNotEmpty())
                                    notificationModel.loadGrades(courseState.courses)
                            }
                            ConsultantScreen(
                                courseState.courses,
                                academic,
                                grades,
                                now,
                                navigator::back,
                            )
                        }
                        entry<AppDestination.Settings> {
                            SettingsScreen(
                                access,
                                navigator::back,
                                themeMode,
                                onThemeChange,
                                onReconnect,
                                backgroundGradient = backgroundGradient,
                                onBackgroundGradientChange = onBackgroundGradientChange,
                                accounts = authState.localAccounts,
                                accountsError = authState.accountsError,
                                accountOperationInProgress = authState.isLoading,
                                onLoadAccounts = onLoadAccounts,
                                onSwitchAccount = onSwitchAccount,
                                onDeleteAccount = onDeleteAccount,
                            ) {
                                navigator.reset()
                                onSignOut()
                            }
                        }
                    },
            )
        }
    }
}
