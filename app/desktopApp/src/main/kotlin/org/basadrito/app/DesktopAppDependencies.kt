package org.basadrito.app

import java.io.File
import org.basadrito.app.data.repository.AcademicRepositoryImpl
import org.basadrito.app.data.repository.AuthRepositoryImpl
import org.basadrito.app.data.repository.CalendarRepositoryImpl
import org.basadrito.app.data.repository.CoursesRepositoryImpl
import org.basadrito.app.data.repository.MoodleAssignmentSubmissionRepository
import org.basadrito.app.data.repository.PersonalAgendaRepositoryImpl
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.database.RoomAcademicCache
import org.basadrito.app.database.RoomAccountIdentityStore
import org.basadrito.app.database.RoomAgendaCache
import org.basadrito.app.database.RoomCourseCache
import org.basadrito.app.database.RoomCourseFileCache
import org.basadrito.app.database.openAcademicDatabase
import org.basadrito.app.di.AppContainer

/** Desktop composition root; Windows protects remembered access for the current OS user. */
internal class DesktopAppDependencies {
    private val directory =
        File(
            System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"),
            if (desktopBeta) "BasadritoBetaData" else "Basadrito",
        )
    private val diagnostics = DesktopDiagnostics(directory)
    val courseFiles = DesktopCourseFiles(directory)
    private val database = openAcademicDatabase(File(directory, "academic-cache.db").absolutePath)
    private val protectedSession =
        if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true))
            WindowsSessionStore(directory)
        else org.basadrito.app.data.session.NoSessionStore
    private val session =
        AcademicSession(store = protectedSession, identities = RoomAccountIdentityStore(database))
    private val cache = RoomCourseCache(database)
    private val courses = CoursesRepositoryImpl(session, cache, academicDiagnostics = diagnostics)
    private val academic =
        AcademicRepositoryImpl(
            session,
            courses,
            RoomAcademicCache(database),
            files = RoomCourseFileCache(database),
            academicDiagnostics = diagnostics,
        )
    val mcp = DesktopMcp(session, database, academic)
    private val agenda = RoomAgendaCache(database)
    private val personal = PersonalAgendaRepositoryImpl(session, agenda)
    val container =
        AppContainer(
            AuthRepositoryImpl(session, cache = cache, accountFiles = courseFiles),
            courses,
            onboardingPreferences = DesktopOnboardingPreferences(),
            appearance = DesktopAppearancePreferences(),
            academicRepository = academic,
            personalRepository = personal,
            calendarRepository =
                CalendarRepositoryImpl(
                    session,
                    academic,
                    personal,
                    agenda,
                    academicDiagnostics = diagnostics,
                ),
            submissions = MoodleAssignmentSubmissionRepository(session),
            diagnostics = diagnostics,
        )

    fun close() {
        mcp.close()
        session.close()
        cache.close()
    }
}
