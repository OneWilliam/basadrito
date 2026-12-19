package org.basadrito.app

import android.app.Application
import android.content.pm.ApplicationInfo
import io.github.smyrgeorge.log4k.Level
import io.github.smyrgeorge.log4k.Logger
import org.basadrito.app.data.intranet.AndroidIntranetEvaluationSession
import org.basadrito.app.data.repository.AcademicRepositoryImpl
import org.basadrito.app.data.repository.AuthRepositoryImpl
import org.basadrito.app.data.repository.CalendarRepositoryImpl
import org.basadrito.app.data.repository.CoursesRepositoryImpl
import org.basadrito.app.data.repository.MoodleAssignmentSubmissionRepository
import org.basadrito.app.data.repository.PersonalAgendaRepositoryImpl
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.data.session.AndroidSessionStore
import org.basadrito.app.database.RoomAcademicCache
import org.basadrito.app.database.RoomAccountIdentityStore
import org.basadrito.app.database.RoomAgendaCache
import org.basadrito.app.database.RoomCourseCache
import org.basadrito.app.database.RoomCourseFileCache
import org.basadrito.app.database.openAcademicDatabase
import org.basadrito.app.di.AppContainer
import org.basadrito.app.domain.diagnostics.Diagnostics

class BasadritoApplication : Application() {
    private val logger = Logger.of("Basadrito")

    private fun diagnostic(message: String) {
        logger.log(Level.WARN, null, emptyMap(), message, emptyArray(), null)
    }

    internal val diagnostics = Diagnostics { event ->
        diagnostic(event.logLine())
        if (
            applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
                event.warningTargets.isNotEmpty()
        ) {
            diagnostic(event.logLine(includeWarningIds = true))
        }
    }
    private val storageDiagnostics = diagnostics
    private val academicDiagnostics = diagnostics
    private val database by lazy { openAcademicDatabase(this) }
    internal val session by lazy {
        AcademicSession(
            AndroidSessionStore(this),
            diagnostics = storageDiagnostics,
            identities = RoomAccountIdentityStore(database),
        )
    }
    private val cache by lazy { RoomCourseCache(database) }
    private val courses by lazy {
        CoursesRepositoryImpl(session, cache, storageDiagnostics, academicDiagnostics)
    }
    private val academic by lazy {
        AcademicRepositoryImpl(
            session,
            courses,
            RoomAcademicCache(database),
            storageDiagnostics,
            academicDiagnostics,
            RoomCourseFileCache(database),
        )
    }
    private val agenda by lazy { RoomAgendaCache(database) }
    private val personal by lazy {
        PersonalAgendaRepositoryImpl(session, agenda, storageDiagnostics)
    }
    private val calendar by lazy {
        CalendarRepositoryImpl(
            session,
            academic,
            personal,
            agenda,
            storageDiagnostics,
            academicDiagnostics,
        )
    }
    // MainActivity is the only screen that runs the foreground grade watcher.
    private var startedGradeScreens = 0
    internal val gradeScreenVisible get() = startedGradeScreens > 0
    internal fun gradeScreenStarted() { startedGradeScreens++ }
    internal fun gradeScreenStopped() { startedGradeScreens-- }

    val evaluationSession by lazy { AndroidIntranetEvaluationSession(session) }

    override fun onCreate() {
        super.onCreate()
        DebugInspector.initialize(this)
        // Comprobación de mensajes sin leer cada 15 min (WorkManager); solo consulta si hay red y batería.
        MessageWatchScheduler.syncWork(this)
        GradeWatchScheduler.syncWork(this)
    }

    val container by lazy {
        AppContainer(
            AuthRepositoryImpl(
                session,
                diagnostics,
                cache = cache,
                storageDiagnostics = storageDiagnostics,
                accountFiles = AndroidCourseFiles(this),
            ),
            courses,
            AndroidOnboardingPreferences(this),
            AndroidAppearancePreferences(this),
            academic,
            personal,
            calendar,
            MoodleAssignmentSubmissionRepository(session),
            diagnostics = diagnostics,
        )
    }
}
