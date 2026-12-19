package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.*
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.feature.averages.*
import org.basadrito.app.feature.calendar.*
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.feature.settings.*
import org.basadrito.app.feature.tools.*
import org.basadrito.app.navigation.AppDestination
import org.basadrito.app.navigation.MainNavigationScaffold

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class CourseLayoutTest {
    private val course = CourseSummary(42, "Programación orientada a objetos", "INF 204")
    private val task =
        AcademicTask(21, 42, "Práctica de laboratorio", null, null, SubmissionState.NEW, false)
    private val sections =
        listOf(
            CourseContentSection(
                "Unidad 1 · Introducción",
                listOf(
                    CourseModule(
                        "Guía de estudio",
                        "Recurso",
                        null,
                        listOf(CourseFile("Guía.pdf", "application/pdf", 1)),
                    ),
                    CourseModule(task.name, "Tarea", null, instanceId = 21, modName = "assign"),
                    CourseModule("Foro de consultas", "Foro", "https://example.org"),
                ),
            ),
            CourseContentSection("Unidad 2 · Colecciones", emptyList()),
            CourseContentSection("Laboratorio", emptyList()),
        )
    private val prefs =
        object : DesktopPreferences {
            override val icon = MutableStateFlow(DesktopIcon.AUTO)
            override val prefer2D = MutableStateFlow(true)
            override val stayInTray = MutableStateFlow(true)

            override fun setIcon(icon: DesktopIcon) = Unit

            override fun setPrefer2D(enabled: Boolean) = Unit

            override fun setStayInTray(enabled: Boolean) = Unit
        }

    @Test
    fun textureGallery() {
        renderGallery(ThemeMode.DARK, "texturas")
        renderGallery(ThemeMode.LIGHT, "texturas-claro")
    }

    private fun renderGallery(mode: ThemeMode, file: String) {
        val styles = TextureStyle.entries
        val scene =
            ImageComposeScene(800, 400, Density(1f)) {
                androidx.compose.foundation.layout.Column {
                    styles.chunked(4).forEach { row ->
                        androidx.compose.foundation.layout.Row {
                            row.forEach { style ->
                                val prefs =
                                    androidx.compose.runtime.remember {
                                        MemoryAppearancePreferences().apply { setTexture(style) }
                                    }
                                BasadritoTheme(mode, appearance = prefs) {
                                    androidx.compose.foundation.layout.Box(Modifier.size(200.dp)) {
                                        Dither(Modifier.fillMaxSize(), hero = true)
                                        androidx.compose.material3.Text(
                                            style.title,
                                            Modifier.padding(12.dp),
                                            color = LocalGlassPalette.current.strong,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        try {
            scene.render().use { image ->
                val bytes = checkNotNull(image.encodeToData()).bytes
                assertTrue(bytes.size > 1000)
                File("build/reports/layout").mkdirs()
                File("build/reports/layout/$file.png").writeBytes(bytes)
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun paletteContrast() {
        for (h in 0..359 step 10) for (s in listOf(0, 50, 100)) for (t in listOf(0, 12)) {
            val palette = AppColorPalette.custom(h, s, t)
            assertTrue(AppColorPalette.fromPreference(palette.name) == palette)
            for (dark in listOf(false, true)) {
                val colors = palette.glass(dark)
                val a = colors.accent.luminance()
                for (bg in listOf(colors.onAccent, colors.panel, colors.base)) {
                    val b = bg.luminance()
                    assertTrue((maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f, palette.name)
                }
            }
        }
    }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun renderWidths() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            renderPages()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun renderPages() {
        for (width in listOf(360, 720, 1024)) for (page in
            listOf(
                "course",
                "settings",
                "task",
                "welcome",
                "intro",
                "login",
                "home",
                "courses",
                "calendar",
                "tools",
                "averages",
                "target",
                "map",
                "consultant",
                "recovery",
                "mcp",
                "chat",
                "notes",
                "shortcuts",
                "search",
                "loading",
            )) {
            val owner =
                object : ViewModelStoreOwner {
                    override val viewModelStore = ViewModelStore()
                }
            val courses = listOf(course, CourseSummary(43, "Matemática discreta", "MAT 205"))
            val feed = AcademicFeed(snapshot = AcademicSnapshot(tasks = listOf(task)))
            val now = kotlin.time.Instant.fromEpochSeconds(1797184800)
            val grades = Result.success(emptyList<CourseGradeDetail>())
            val scene =
                ImageComposeScene(width, 800, Density(1f)) {
                    BasadritoTheme(
                        if (width == 360) ThemeMode.LIGHT else ThemeMode.DARK,
                        appearance = MemoryAppearancePreferences(initialBackgroundGradient = true),
                    ) {
                        Surface(Modifier.fillMaxSize()) {
                            PreviewFrame(page, width) {
                                if (page == "loading") {
                                    CourseSkeleton()
                                } else if (page == "notes") {
                                    ReleasePanel("0.1.0-beta.8") {}
                                } else if (page == "search" || page == "shortcuts") {
                                    val term = if (page == "search") "program" else ""
                                    val results =
                                        org.basadrito.app.navigation.searchHits(
                                            term,
                                            courses,
                                            feed.snapshot,
                                            mapOf(42 to sections),
                                        )
                                    org.basadrito.app.navigation.CommandPanel(
                                        term,
                                        {},
                                        results,
                                        true,
                                        true,
                                        false,
                                        0,
                                        {},
                                        {},
                                        {},
                                    )
                                } else if (page == "chat") {
                                    val sample =
                                        object : CampusMessages {
                                            override suspend fun people(course: Int) =
                                                Result.success(emptyList<CampusPerson>())

                                            override suspend fun recent(offset: Int) =
                                                Result.success(emptyList<CampusThread>())

                                            override suspend fun history(peer: Int, offset: Int) =
                                                Result.success(
                                                    listOf(
                                                        CampusMessage(
                                                            2,
                                                            true,
                                                            "Sí, está en la primera unidad.",
                                                            1797184800,
                                                        ),
                                                        CampusMessage(
                                                            1,
                                                            false,
                                                            "¿Ya está disponible la guía?",
                                                            1797184700,
                                                        ),
                                                    )
                                                )

                                            override suspend fun send(
                                                peer: Int,
                                                text: String,
                                            ): Result<Unit> = error("Preview")

                                            override suspend fun avatar(
                                                url: String
                                            ): Result<ByteArray> = error("Preview")
                                        }
                                    androidx.compose.foundation.layout.Column(
                                        Modifier.fillMaxSize().padding(16.dp)
                                    ) {
                                        ChatPanel(sample, CampusPerson(7, "Ana"), false) {}
                                    }
                                } else if (page == "mcp") {
                                    val sample =
                                        androidx.compose.runtime.remember {
                                            object : McpControls {
                                                override val state =
                                                    MutableStateFlow(
                                                        McpStatus(
                                                            true,
                                                            3848,
                                                            running = true,
                                                            signedIn = true,
                                                            clients =
                                                                listOf(
                                                                    McpClient(
                                                                        "1",
                                                                        "Codex",
                                                                        true,
                                                                        2,
                                                                        "14/12 10:08",
                                                                        "items_curso",
                                                                    ),
                                                                    McpClient("2", "Editor", true),
                                                                    McpClient(
                                                                        "3",
                                                                        "Cliente local",
                                                                        false,
                                                                        1,
                                                                        "14/12 10:05",
                                                                        "tareas",
                                                                    ),
                                                                ),
                                                        )
                                                    )

                                                override fun configure(
                                                    enabled: Boolean,
                                                    port: Int,
                                                ) = Unit

                                                override fun copyUrl() = Unit

                                                override fun addClient(name: String) = false

                                                override fun setTools(
                                                    id: String,
                                                    allowed: Set<String>,
                                                ) = Unit

                                                override fun revoke(id: String) = Unit
                                            }
                                        }
                                    McpSettings(sample)
                                } else if (page == "courses")
                                    DashboardScreen(courses, false, null, {}, academic = feed)
                                else if (page == "calendar")
                                    CompositionLocalProvider(
                                        LocalViewModelStoreOwner provides owner
                                    ) {
                                        val sample = object : CalendarRepository by NoCalendarRepository {
                                            override fun observe(month: CalendarMonth) = kotlinx.coroutines.flow.flowOf(
                                                CalendarFeed(
                                                    events = listOf(
                                                        CalendarEvent("class", "19.08444 Ingeniería web (A)", "Laboratorio 04",
                                                            institutionToday(), "08:30", CalendarOrigin.CLASS, endTime = "10:00"),
                                                        CalendarEvent("task", "Práctica de laboratorio", "Programación",
                                                            institutionToday(), "11:30", CalendarOrigin.MOODLE),
                                                        CalendarEvent("math", "Matemática III", "Aula 12",
                                                            institutionToday(), "14:00", CalendarOrigin.CLASS, endTime = "15:40"),
                                                    ),
                                                    hasTasks = true,
                                                    hasSchedule = true,
                                                )
                                            )
                                        }
                                        CalendarRoute({ CalendarViewModel(sample) }, {})
                                    }
                                else if (page == "home")
                                    CompositionLocalProvider(
                                        LocalViewModelStoreOwner provides owner
                                    ) {
                                        HomeRoute(
                                            PortalAccess(
                                                StudentIdentity("demo", "Estudiante de prueba"),
                                                true,
                                                AccountId("demo"),
                                            ),
                                            {
                                                DashboardViewModel(
                                                    object :
                                                        org.basadrito.app.domain.courses.CoursesRepository {
                                                        override suspend fun getCourses() =
                                                            Result.success(courses)
                                                    }
                                                )
                                            },
                                            {},
                                        )
                                    }
                                else if (page == "recovery")
                                    org.basadrito.app.feature.auth.SessionRecoveryScreen(
                                        org.basadrito.app.feature.auth.AuthUiState(
                                            isLoading = true
                                        ),
                                        {},
                                        {},
                                    )
                                else if (page == "tools")
                                    ToolsScreen(
                                        courses,
                                        feed,
                                        grades,
                                        now,
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                    )
                                else if (page == "averages") AveragesScreen(courses, grades, {}, {})
                                else if (page == "target")
                                    CourseTargetScreen(course.id, courses, grades, {}, {})
                                else if (page == "map") CampusMapScreen(courses, feed, now, {})
                                else if (page == "consultant")
                                    ConsultantScreen(courses, feed, grades, now, {})
                                else if (page == "login")
                                    org.basadrito.app.feature.auth.LoginScreen(
                                        org.basadrito.app.feature.auth.AuthUiState(),
                                        {},
                                        {},
                                        {},
                                        {},
                                    )
                                else if (page == "welcome" || page == "intro")
                                    org.basadrito.app.feature.onboarding.OnboardingScreen(
                                        if (page == "welcome") 0 else 1,
                                        {},
                                        {},
                                    )
                                else if (page == "task")
                                    TaskDetailDesktop(
                                        course,
                                        task.copy(
                                            description =
                                                "Diseña una clase que represente un libro. Incluye título, autor y año de publicación. Adjunta el código y un ejemplo de uso.",
                                            attachments =
                                                listOf(
                                                    TaskAttachment(
                                                        "Práctica 01.pdf",
                                                        "application/pdf",
                                                        128400,
                                                    )
                                                ),
                                        ),
                                        TaskDetailUiState(
                                            detail =
                                                AssignmentSubmissionDetail(
                                                    description =
                                                        "Diseña una clase que represente un libro. Incluye título, autor y año de publicación. Adjunta el código y un ejemplo de uso.",
                                                    attachments =
                                                        listOf(
                                                            TaskAttachment(
                                                                "Práctica 01.pdf",
                                                                "application/pdf",
                                                                128400,
                                                            )
                                                        ),
                                                    state = SubmissionState.DRAFT,
                                                    files =
                                                        listOf(
                                                            AssignmentSubmissionFile(
                                                                "Biblioteca.zip",
                                                                "application/zip",
                                                                24576,
                                                            )
                                                        ),
                                                    graded = false,
                                                    grade = null,
                                                    policy =
                                                        AssignmentUploadPolicy(
                                                            false,
                                                            null,
                                                            1024000,
                                                        ),
                                                    canSubmit = true,
                                                    submitExplanation = null,
                                                    canEdit = true,
                                                    canReplaceFile = true,
                                                )
                                        ),
                                        true,
                                        true,
                                        null,
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                    )
                                else if (page == "settings")
                                    CompositionLocalProvider(
                                        LocalDesktopPreferences provides
                                            if (width >= 840) prefs else null
                                    ) {
                                        SettingsScreen(
                                            PortalAccess(
                                                StudentIdentity("demo", "Estudiante de prueba"),
                                                true,
                                                AccountId("demo"),
                                            ),
                                            {},
                                            ThemeMode.SYSTEM,
                                            {},
                                            {},
                                            backgroundGradient = true,
                                            systemNotificationsAvailable = true,
                                            gradeNotificationsAvailable = width < 840,
                                            onSignOut = {},
                                        )
                                    }
                                else
                                    CourseDetailScreen(
                                        course,
                                        listOf(course),
                                        AcademicSnapshot(tasks = listOf(task)),
                                        {},
                                        contents = Result.success(sections),
                                        canDownload = true,
                                    )
                            }
                        }
                    }
                }
            try {
                scene.render(0L).close()
                scene.render(16_000_000L).close()
                scene.render(1_000_000_000L).use { image ->
                    val bytes = checkNotNull(image.encodeToData()).bytes
                    assertTrue(bytes.size > 1000)
                    File("build/reports/layout").mkdirs()
                    File("build/reports/layout/" + page + "-$width.png").writeBytes(bytes)
                }
            } finally {
                scene.close()
                owner.viewModelStore.clear()
            }
        }
    }
}

@Composable
private fun PreviewFrame(page: String, width: Int, content: @Composable () -> Unit) {
    val destination =
        when (page) {
            "home" -> AppDestination.Home
            "courses" -> AppDestination.Courses
            "course",
            "task" -> AppDestination.CourseDetail(42)
            "settings" -> AppDestination.Settings
            "calendar" -> AppDestination.Calendar
            "tools" -> AppDestination.Tools
            "averages" -> AppDestination.Averages
            "target" -> AppDestination.CourseTarget(42)
            "map" -> AppDestination.CampusMap
            "consultant" -> AppDestination.Consultant
            else -> null
        }
    if (page == "notes" || page == "search" || page == "shortcuts") {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Dither(Modifier.fillMaxSize())
            content()
        }
    } else if (destination != null && width < 840) {
        MainNavigationScaffold(destination, {}, backgroundGradient = true, content = content)
    } else {
        if (destination != null) Dither(Modifier.fillMaxSize())
        content()
    }
}
