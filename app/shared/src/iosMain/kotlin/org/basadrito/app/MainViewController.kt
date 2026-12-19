package org.basadrito.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.ComposeUIViewController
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
import org.basadrito.app.designsystem.LocalAppIconPreferences
import org.basadrito.app.di.AppContainer
import platform.UIKit.UIApplication

/** iOS composition root. Keychain persistence and device validation are still pending. */
fun MainViewController(): platform.UIKit.UIViewController {
    val database = openAcademicDatabase()
    val session = AcademicSession(identities = RoomAccountIdentityStore(database))
    val cache = RoomCourseCache(database)
    val courses = CoursesRepositoryImpl(session, cache)
    val academic =
        AcademicRepositoryImpl(
            session,
            courses,
            RoomAcademicCache(database),
            files = RoomCourseFileCache(database),
        )
    val agenda = RoomAgendaCache(database)
    val personal = PersonalAgendaRepositoryImpl(session, agenda)
    val container =
        AppContainer(
            AuthRepositoryImpl(session, cache = cache),
            courses,
            appearance = IosAppearancePreferences(),
            academicRepository = academic,
            personalRepository = personal,
            calendarRepository = CalendarRepositoryImpl(session, academic, personal, agenda),
            submissions = MoodleAssignmentSubmissionRepository(session),
        )
    val application = UIApplication.sharedApplication
    val iconPreferences = if (application.supportsAlternateIcons) IosAppIconPreferences(application) else null
    return ComposeUIViewController {
        DisposableEffect(session) {
            onDispose {
                session.close()
                cache.close()
            }
        }
        CompositionLocalProvider(LocalAppIconPreferences provides iconPreferences) {
            App(container)
        }
    }
}
